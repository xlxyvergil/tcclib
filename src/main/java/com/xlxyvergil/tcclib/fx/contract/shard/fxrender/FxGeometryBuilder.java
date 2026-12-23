package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamCornerView;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamKind;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamView;
import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxDisplayPlane;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxInstanceId;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleView;
import com.xlxyvergil.tcclib.client.fx.api.FxRenderContext;
import com.xlxyvergil.tcclib.client.fx.api.FxRibbonPoint;
import com.xlxyvergil.tcclib.client.fx.api.FxRibbonView;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailUvMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailWidthBasis;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Pure-Java CPU geometry stage of fx-render. It consumes the frozen read-only frame snapshot and
 * produces ordered, material-grouped triangle meshes for the version-specific GL uploader:
 *
 * <ul>
 *   <li>camera-facing and horizontal particle quads (separate code paths; real Photon 1.20.1
 *       {@code TileParticle.render} emits the four corners at +-size per axis, so {@code size} is the
 *       world-space HALF extent and the full edge is {@code 2*size}; rotation applied in the quad plane);</li>
 *   <li>history ribbons from persistent points old-&gt;new (never individual round particles),
 *       with stable per-point sides, degenerate/short/collinear fallbacks, STRETCH/TILE UV;</li>
 *   <li>camera-facing beam strips from source to destination with per-corner width/colour/UV and
 *       a deterministic fallback basis when the view direction is near collinear with the beam.</li>
 * </ul>
 *
 * No simulation state is written. All colour/alpha values in the views are final and passed
 * through unchanged (never re-multiplied). Numeric conventions marked CANDIDATE in the handoff
 * await real-jar render-oracle calibration.
 */
public final class FxGeometryBuilder {

    /** Verified by the C3b BeamParticle.render vertex oracle: normal = normalize((from-camera) x direction) * width; total separation is 2*width. */
    public static final float BEAM_HALF_WIDTH_FACTOR = 1.0f;
    /** Legacy C2 name retained for source compatibility; beams now span U along the length, not across. */
    @Deprecated
    public static final float BEAM_ACROSS_SPAN = 1.0f;
    /** C3b real-jar oracle: texture U runs source->destination over one span and both ends share the signed scroll offset; V runs across the strip. */
    public static final float BEAM_LENGTH_SPAN = 1.0f;
    /** Below this tangent length a ribbon segment is treated as coincident. */
    public static final float RIBBON_MIN_SEGMENT = 1.0e-7f;
    /** Relative cross-product threshold below which tangent/beam direction is view-collinear. */
    public static final float COLLINEAR_EPS = 1.0e-5f;

    private record BatchKey(FxMaterial material, FxBloomBinding bloom, boolean repeatS) {
    }

    private static final class Mesh {
        float[] v = new float[FxGeometryBatch.FLOATS_PER_VERTEX * 16];
        int vf;
        int[] idx = new int[24];
        int ic;
        final int order;
        boolean repeatS;

        Mesh(int order) {
            this.order = order;
        }

        int vertex(float x, float y, float z, float u, float vv, FxColor c) {
            if (vf + FxGeometryBatch.FLOATS_PER_VERTEX > v.length) {
                v = java.util.Arrays.copyOf(v, v.length * 2);
            }
            int base = vf;
            v[vf++] = x;
            v[vf++] = y;
            v[vf++] = z;
            v[vf++] = u;
            v[vf++] = vv;
            v[vf++] = c.red();
            v[vf++] = c.green();
            v[vf++] = c.blue();
            v[vf++] = c.alpha();
            return base / FxGeometryBatch.FLOATS_PER_VERTEX;
        }

        void tri(int a, int b, int c) {
            if (ic + 3 > idx.length) idx = java.util.Arrays.copyOf(idx, idx.length * 2);
            idx[ic++] = a;
            idx[ic++] = b;
            idx[ic++] = c;
        }

        void quad(int a, int b, int c, int d) {
            tri(a, b, c);
            tri(a, c, d);
        }

        boolean empty() {
            return ic == 0;
        }
    }

    public FxFrameGeometry build(FxFrameSnapshot snapshot, FxRenderContext context, FxRenderDefinitionResolver resolver) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(resolver, "resolver");
        FxCameraBasis basis = FxCameraBasis.fromModelView(context.modelView());
        FxVec3 cam = context.cameraPosition();
        if (!finite(cam.x()) || !finite(cam.y()) || !finite(cam.z())) {
            cam = new FxVec3(0f, 0f, 0f);
        }
        LinkedHashMap<BatchKey, Mesh> meshes = new LinkedHashMap<>();
        LinkedHashSet<String> diagnostics = new LinkedHashSet<>();
        int[] nextOrder = {0};

        List<FxParticleView> particles = snapshot.particles();
        for (FxParticleView p : particles) {
            addParticle(p, basis, meshes, diagnostics, nextOrder);
        }
        List<FxRibbonView> ribbons = snapshot.ribbons();
        for (FxRibbonView r : ribbons) {
            addRibbon(r, cam, resolver, meshes, diagnostics, nextOrder);
        }
        List<FxBeamView> beams = snapshot.beams();
        for (FxBeamView b : beams) {
            addBeam(b, cam, meshes, diagnostics, nextOrder);
        }

        ArrayList<FxGeometryBatch> opaque = new ArrayList<>();
        ArrayList<FxGeometryBatch> transparent = new ArrayList<>();
        for (Map.Entry<BatchKey, Mesh> e : meshes.entrySet()) {
            Mesh m = e.getValue();
            if (m.empty()) continue;
            float[] verts = java.util.Arrays.copyOf(m.v, m.vf);
            int[] inds = java.util.Arrays.copyOf(m.idx, m.ic);
            float maxDist = 0f;
            float cx = cam.x(), cy = cam.y(), cz = cam.z();
            for (int i = 0; i < m.vf; i += FxGeometryBatch.FLOATS_PER_VERTEX) {
                float dx = m.v[i] - cx, dy = m.v[i + 1] - cy, dz = m.v[i + 2] - cz;
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d > maxDist) maxDist = d;
            }
            FxGeometryBatch batch = new FxGeometryBatch(e.getKey().material(), e.getKey().bloom(), verts, inds, m.order, maxDist, e.getKey().repeatS());
            if (batch.isOpaque()) opaque.add(batch);
            else transparent.add(batch);
        }
        // Transparent batches: back-to-front by farthest vertex; stable first-seen order on ties.
        transparent.sort(Comparator.comparingDouble((FxGeometryBatch b) -> -(double) b.cameraDistance())
                .thenComparingInt(FxGeometryBatch::firstOrder));
        ArrayList<FxGeometryBatch> ordered = new ArrayList<>(opaque.size() + transparent.size());
        ordered.addAll(opaque);
        ordered.addAll(transparent);
        return new FxFrameGeometry(ordered, new ArrayList<>(diagnostics), snapshot.bloomProfile(),
                particles.size(), ribbons.size(), beams.size(), basis);
    }

    // ------------------------------------------------------------------ material gating

    private static boolean acceptMaterial(FxMaterial m, Set<String> diags) {
        String who = m.texture().namespace() + ":" + m.texture().path();
        if (m.blend() == FxBlendMode.VERSION_PROFILE) {
            diags.add("unsupported VERSION_PROFILE blend (profileId='" + m.profileId() + "', texture " + who + "); layer skipped");
            return false;
        }
        if (!FxOwnAssets.isSupportedTexture(m.texture())) {
            diags.add("unsupported texture asset " + who + " (not an own generated asset); layer skipped");
            return false;
        }
        if (!FxOwnAssets.isSupportedShader(m.shader())) {
            diags.add("unsupported shader asset " + m.shader().get().namespace() + ":" + m.shader().get().path() + "; layer skipped");
            return false;
        }
        if (m.lit()) {
            diags.add("material lit=true (" + who + "): no world-light terms are sampled by this runtime; rendered unlit (UNVERIFIED)");
        }
        return true;
    }

    private static Mesh mesh(LinkedHashMap<BatchKey, Mesh> meshes, FxMaterial material, FxBloomBinding bloom, int[] nextOrder) {
        return mesh(meshes, material, bloom, nextOrder, false);
    }

    private static Mesh mesh(LinkedHashMap<BatchKey, Mesh> meshes, FxMaterial material, FxBloomBinding bloom, int[] nextOrder, boolean repeatS) {
        BatchKey key = new BatchKey(material, bloom, repeatS);
        Mesh m = meshes.get(key);
        if (m == null) {
            m = new Mesh(nextOrder[0]++);
            meshes.put(key, m);
        }
        return m;
    }

    private static boolean finite(float... v) {
        for (float f : v) if (!Float.isFinite(f)) return false;
        return true;
    }

    private static boolean usableColor(FxColor c) {
        return finite(c.red(), c.green(), c.blue(), c.alpha());
    }

    // ------------------------------------------------------------------ particles

    private static void addParticle(FxParticleView p, FxCameraBasis basis, LinkedHashMap<BatchKey, Mesh> meshes,
                                    Set<String> diags, int[] nextOrder) {
        FxMaterial material = p.material();
        if (!acceptMaterial(material, diags)) return;
        FxColor c = p.color();
        FxVec3 pos = p.position();
        float size = p.size();
        float rot = p.rotation();
        if (!finite(pos.x(), pos.y(), pos.z(), size, rot) || !usableColor(c)) {
            diags.add("particle of emitter '" + p.emitterId() + "' has non-finite geometry/colour; skipped");
            return;
        }
        if (!(size > 0f) || !(c.alpha() > 0f)) return;
        // C3b spark-calibration real-jar oracle (TileParticle.render billboard branch): corners start at
        // (-1,-1),( -1,1),(1,1),(1,-1), are multiplied by realSize.x/y and never by 0.5, so an authored
        // startSize of 0.06 yields a 0.12-block edge at birth. size is therefore the half extent.
        float half = size;
        float[] xyz = new float[12];
        if (material.plane() == FxDisplayPlane.HORIZONTAL) {
            float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
            // quad in world XZ plane (y up), rotated about the world X axis by the view rotation angle
            float[][ ] lx = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
            for (int i = 0; i < 4; i++) {
                float x = lx[i][0], z = lx[i][1];
                xyz[i * 3] = pos.x() + x;
                xyz[i * 3 + 1] = pos.y() - z * sn;
                xyz[i * 3 + 2] = pos.z() + z * cs;
            }
        } else {
            // camera-facing billboard rotated in its own plane about the view direction
            float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
            float ex = basis.rightX() * cs + basis.upX() * sn;
            float ey = basis.rightY() * cs + basis.upY() * sn;
            float ez = basis.rightZ() * cs + basis.upZ() * sn;
            float ux = -basis.rightX() * sn + basis.upX() * cs;
            float uy = -basis.rightY() * sn + basis.upY() * cs;
            float uz = -basis.rightZ() * sn + basis.upZ() * cs;
            // BL, BR, TR, TL (counter-clockwise seen by the camera)
            float[][] s = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int i = 0; i < 4; i++) {
                float a = s[i][0] * half, b = s[i][1] * half;
                xyz[i * 3] = pos.x() + ex * a + ux * b;
                xyz[i * 3 + 1] = pos.y() + ey * a + uy * b;
                xyz[i * 3 + 2] = pos.z() + ez * a + uz * b;
            }
        }
        Mesh m = mesh(meshes, material, p.bloom(), nextOrder);
        // UV: BL(0,1) BR(1,1) TR(1,0) TL(0,0) so the PNG top row maps onto +up / -z.
        float[] uu = {0f, 1f, 1f, 0f};
        float[] vv = {1f, 1f, 0f, 0f};
        int base = -1;
        for (int i = 0; i < 4; i++) {
            int vi = m.vertex(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2], uu[i], vv[i], c);
            if (base < 0) base = vi;
        }
        m.quad(base, base + 1, base + 2, base + 3);
    }

    // ------------------------------------------------------------------ ribbons

    private static void addRibbon(FxRibbonView r, FxVec3 cam, FxRenderDefinitionResolver resolver,
                                  LinkedHashMap<BatchKey, Mesh> meshes, Set<String> diags, int[] nextOrder) {
        FxMaterial material = r.material();
        if (!acceptMaterial(material, diags)) return;
        String tag = "ribbon '" + r.emitterId() + "' of instance " + r.instanceId();
        FxTrailWidthBasis basis = r.widthBasis();
        if (basis == FxTrailWidthBasis.VERSION_PROFILE) basis = FxTrailWidthBasis.WORLD_HALF_WIDTH;
        final float widthScale;
        if (basis == FxTrailWidthBasis.WORLD_HALF_WIDTH) {
            widthScale = 1f;
        } else if (basis == FxTrailWidthBasis.WORLD_FULL_WIDTH) {
            widthScale = 0.5f;
        } else {
            diags.add(tag + ": width basis " + basis + " cannot be resolved without the owning particle size; skipped");
            return;
        }
        FxTrailSpec spec;
        try {
            Optional<FxTrailSpec> found = resolver.trailSpec(r.instanceId(), r.emitterId());
            if (found == null || found.isEmpty()) {
                diags.add(tag + ": definition resolver has no FxTrailSpec (instance/emitter unknown); skipped");
                return;
            }
            spec = found.get();
        } catch (RuntimeException ex) {
            diags.add(tag + ": definition resolver failed (" + ex.getClass().getSimpleName() + "); skipped");
            return;
        }
        FxTrailUvMode uvMode = r.uvMode() == FxTrailUvMode.VERSION_PROFILE ? FxTrailUvMode.STRETCH : r.uvMode();
        FxVec2 tiling = r.uvTiling();
        List<FxRibbonPoint> points = r.pointsOldToNew();
        int n = points.size();
        if (n < 2) return;
        float[] px = new float[n], py = new float[n], pz = new float[n], pw = new float[n];
        float[] pr = new float[n], pg = new float[n], pb = new float[n], pa = new float[n];
        for (int i = 0; i < n; i++) {
            FxRibbonPoint pt = points.get(i);
            FxVec3 q = pt.position();
            FxColor c = pt.color();
            if (!finite(q.x(), q.y(), q.z(), pt.width()) || !usableColor(c) || !Float.isFinite(pt.width())) {
                diags.add(tag + ": non-finite history point " + i + "; ribbon skipped");
                return;
            }
            px[i] = q.x(); py[i] = q.y(); pz[i] = q.z();
            pw[i] = pt.width() * widthScale; // stored as HALF width (HALF basis scale 1, FULL basis scale 0.5)
            pr[i] = c.red(); pg[i] = c.green(); pb[i] = c.blue(); pa[i] = c.alpha();
        }
        boolean smooth = false;
        try {
            smooth = spec.smooth();
        } catch (RuntimeException ex) {
            diags.add(tag + ": FxTrailSpec unreadable; skipped");
            return;
        }
        if (smooth) {
            diags.add(tag + ": smooth=true rendered with one Chaikin corner-cutting pass (candidate; UNVERIFIED against TrailParticle smooth path)");
            int m = n;
            // endpoints + two corner-cut points per segment
            int out = 2 * (m - 1) + 2;
            float[] nx = new float[out], ny = new float[out], nz = new float[out], nw = new float[out];
            float[] nr = new float[out], ng = new float[out], nb = new float[out], na = new float[out];
            int o = 0;
            nx[o] = px[0]; ny[o] = py[0]; nz[o] = pz[0]; nw[o] = pw[0]; nr[o] = pr[0]; ng[o] = pg[0]; nb[o] = pb[0]; na[o] = pa[0]; o++;
            for (int i = 0; i < m - 1; i++) {
                for (int k = 0; k < 2; k++) {
                    float t0 = k == 0 ? 0.75f : 0.25f;
                    float t1 = 1f - t0;
                    nx[o] = px[i] * t0 + px[i + 1] * t1;
                    ny[o] = py[i] * t0 + py[i + 1] * t1;
                    nz[o] = pz[i] * t0 + pz[i + 1] * t1;
                    nw[o] = pw[i] * t0 + pw[i + 1] * t1;
                    nr[o] = pr[i] * t0 + pr[i + 1] * t1;
                    ng[o] = pg[i] * t0 + pg[i + 1] * t1;
                    nb[o] = pb[i] * t0 + pb[i + 1] * t1;
                    na[o] = pa[i] * t0 + pa[i + 1] * t1;
                    o++;
                }
            }
            nx[o] = px[m - 1]; ny[o] = py[m - 1]; nz[o] = pz[m - 1]; nw[o] = pw[m - 1];
            nr[o] = pr[m - 1]; ng[o] = pg[m - 1]; nb[o] = pb[m - 1]; na[o] = pa[m - 1];
            px = nx; py = ny; pz = nz; pw = nw; pr = nr; pg = ng; pb = nb; pa = na;
            n = out;
        }
        // per-segment side vectors with continuity + deterministic collinear fallback
        float[] sxs = new float[n - 1], sys = new float[n - 1], szs = new float[n - 1];
        float psideX = 0f, psideY = 0f, psideZ = 0f;
        boolean havePrev = false;
        for (int i = 0; i < n - 1; i++) {
            float dx = px[i + 1] - px[i], dy = py[i + 1] - py[i], dz = pz[i + 1] - pz[i];
            float dlen = len(dx, dy, dz);
            float sx = 0f, sy = 0f, sz = 0f;
            boolean ok = false;
            if (dlen >= RIBBON_MIN_SEGMENT) {
                float mx = (px[i] + px[i + 1]) * 0.5f - cam.x();
                float my = (py[i] + py[i + 1]) * 0.5f - cam.y();
                float mz = (pz[i] + pz[i + 1]) * 0.5f - cam.z();
                float vlen = len(mx, my, mz);
                // side = normalize(tangent x toCamera)
                sx = dy * mz - dz * my;
                sy = dz * mx - dx * mz;
                sz = dx * my - dy * mx;
                float slen = len(sx, sy, sz);
                if (slen > COLLINEAR_EPS * dlen * Math.max(vlen, 1e-6f) && slen > 0f) {
                    sx /= slen; sy /= slen; sz /= slen;
                    ok = true;
                } else if (havePrev) {
                    // keep the previous ribbon side as perpendicular as possible to this tangent
                    float dot = psideX * dx + psideY * dy + psideZ * dz;
                    float k = dot / (dlen * dlen);
                    sx = psideX - dx * k; sy = psideY - dy * k; sz = psideZ - dz * k;
                    float sl = len(sx, sy, sz);
                    if (sl > 1e-4f) {
                        sx /= sl; sy /= sl; sz /= sl;
                        ok = true;
                    }
                }
                if (!ok) {
                    // stable fallback basis: tangent x reference axis least parallel to the tangent
                    float ax = 0f, ay = 1f, az = 0f;
                    if (Math.abs(dy) > 0.9f * dlen) { ax = 1f; ay = 0f; az = 0f; }
                    sx = dy * az - dz * ay;
                    sy = dz * ax - dx * az;
                    sz = dx * ay - dy * ax;
                    float sl = len(sx, sy, sz);
                    if (sl > 0f) {
                        sx /= sl; sy /= sl; sz /= sl;
                        ok = true;
                    }
                }
            } else if (havePrev) {
                sx = psideX; sy = psideY; sz = psideZ;
                ok = true;
            }
            if (!ok) {
                // fully degenerate segment with no previous side: deterministic world basis
                float ax = 0f, ay = 0f, az = 1f;
                if (dlen >= RIBBON_MIN_SEGMENT) {
                    float nx = dx / dlen, ny = dy / dlen, nz = dz / dlen;
                    if (Math.abs(nz) > 0.9f) { ax = 1f; ay = 0f; az = 0f; }
                    sx = ny * az - nz * ay; sy = nz * ax - nx * az; sz = nx * ay - ny * ax;
                    float sl = len(sx, sy, sz);
                    if (sl > 0f) { sx /= sl; sy /= sl; sz /= sl; }
                    else { sx = 1f; sy = 0f; sz = 0f; }
                } else {
                    sx = 1f; sy = 0f; sz = 0f;
                }
            }
            if (havePrev && (sx * psideX + sy * psideY + sz * psideZ) < 0f) {
                sx = -sx; sy = -sy; sz = -sz;
            }
            sxs[i] = sx; sys[i] = sy; szs[i] = sz;
            psideX = sx; psideY = sy; psideZ = sz;
            havePrev = true;
        }
        Mesh m = mesh(meshes, material, r.bloom(), nextOrder, uvMode == FxTrailUvMode.TILE);
        int base = -1;
        for (int i = 0; i < n; i++) {
            float sx, sy, sz;
            if (i == 0) {
                sx = sxs[0]; sy = sys[0]; sz = szs[0];
            } else if (i == n - 1) {
                sx = sxs[n - 2]; sy = sys[n - 2]; sz = szs[n - 2];
            } else {
                sx = sxs[i - 1] + sxs[i]; sy = sys[i - 1] + sys[i]; sz = szs[i - 1] + szs[i];
                float sl = len(sx, sy, sz);
                if (sl > 1e-4f) { sx /= sl; sy /= sl; sz /= sl; }
                else { sx = sxs[i]; sy = sys[i]; sz = szs[i]; }
            }
            float half = pw[i];
            float norm = n <= 1 ? 0f : i / (float) (n - 1);
            float u;
            float vL, vR;
            if (uvMode == FxTrailUvMode.TILE) {
                u = norm * tiling.x();
                vL = 0f;
                vR = tiling.y();
            } else {
                u = norm;
                vL = 0f;
                vR = 1f;
            }
            FxColor col = new FxColor(pr[i], pg[i], pb[i], pa[i]);
            int left = m.vertex(px[i] + sx * half, py[i] + sy * half, pz[i] + sz * half, u, vL, col);
            if (base < 0) base = left;
            m.vertex(px[i] - sx * half, py[i] - sy * half, pz[i] - sz * half, u, vR, col);
        }
        for (int i = 0; i < n - 1; i++) {
            int l0 = base + i * 2, r0 = l0 + 1, l1 = l0 + 2, r1 = l0 + 3;
            m.tri(l0, r0, r1);
            m.tri(l0, r1, l1);
        }
    }

    // ------------------------------------------------------------------ beams

    private static void addBeam(FxBeamView b, FxVec3 cam, LinkedHashMap<BatchKey, Mesh> meshes,
                                Set<String> diags, int[] nextOrder) {
        FxMaterial material = b.material();
        if (!acceptMaterial(material, diags)) return;
        String tag = "beam '" + b.emitterId() + "'";
        FxBeamKind kind = b.kind();
        if (kind == FxBeamKind.VERSION_PROFILE) {
            diags.add(tag + ": VERSION_PROFILE beam topology is not registered; skipped");
            return;
        }
        List<FxBeamCornerView> corners = b.corners();
        if (corners.size() < 4) {
            diags.add(tag + ": expected 4 corners for the candidate beam layout, got " + corners.size() + "; skipped");
            return;
        }
        FxVec3 s = b.source(), e = b.destination();
        if (!finite(s.x(), s.y(), s.z(), e.x(), e.y(), e.z())) {
            diags.add(tag + ": non-finite source/destination; skipped");
            return;
        }
        float dx = e.x() - s.x(), dy = e.y() - s.y(), dz = e.z() - s.z();
        float dlen = len(dx, dy, dz);
        if (!(dlen > RIBBON_MIN_SEGMENT)) return;
        float mx = s.x() - cam.x();
        float my = s.y() - cam.y();
        float mz = s.z() - cam.z();
        float vlen = len(mx, my, mz);
        // C3b real-jar oracle: normal = normalize((from - camera) x direction) with from = source.
        float sx = my * dz - mz * dy;
        float sy = mz * dx - mx * dz;
        float sz = mx * dy - my * dx;
        float slen = len(sx, sy, sz);
        if (!(slen > COLLINEAR_EPS * dlen * Math.max(vlen, 1e-6f))) {
            float nx = dx / dlen, ny = dy / dlen, nz = dz / dlen;
            float ax = 0f, ay = 1f, az = 0f;
            if (Math.abs(ny) > 0.9f) { ax = 1f; ay = 0f; az = 0f; }
            sx = ny * az - nz * ay;
            sy = nz * ax - nx * az;
            sz = nx * ay - ny * ax;
            slen = len(sx, sy, sz);
            if (!(slen > 1e-9f)) {
                sx = 1f; sy = 0f; sz = 0f; slen = 1f;
            }
        }
        sx /= slen; sy /= slen; sz /= slen;
        // C3b real-jar beam vertex oracle (BeamParticle.render lines 161-189 behaviour):
        //   source = (u0 + offset, v0), destination = (u1 + offset, v1), offset = -emit(t), u0/v0/u1/v1 = (0,0,1,1);
        //   U therefore runs ALONG the strip and V ACROSS it, with V=0 on the first/+side and fourth/-side
        //   vertices and V=1 on the second/-side and third/+side vertices. Offset is negative for the
        //   authored 0..1 scroll curve, so S must repeat (texture wraps) rather than clamp.
        // Kernel snapshot convention: uvOffset.x carries the signed longitudinal scroll (same on all four
        // corners), uvOffset.y carries the V base on the source corners and V base + tiling.y on the
        // destination corners. The old C2 transposed layout (U across, V along) is retired.
        float uOffset = corners.get(0).uvOffset().x();
        float vBase = corners.get(0).uvOffset().y();
        float vSpan = corners.get(2).uvOffset().y() - vBase;
        if (!finite(uOffset, vBase, vSpan)) {
            diags.add(tag + ": non-finite beam UV offset/span; skipped");
            return;
        }
        Mesh m = mesh(meshes, material, b.bloom(), nextOrder, true);
        int base = -1;
        for (int c = 0; c < 4; c++) {
            FxBeamCornerView corner = corners.get(c);
            FxColor col = corner.color();
            if (!finite(corner.width(), corner.uvOffset().x(), corner.uvOffset().y(), corner.phaseTicks()) || !usableColor(col)) {
                diags.add(tag + ": non-finite corner " + c + "; beam skipped");
                return;
            }
            int end = (c >> 1) & 1;
            int sideIdx = c & 1;
            float bx = end == 0 ? s.x() : e.x();
            float by = end == 0 ? s.y() : e.y();
            float bz = end == 0 ? s.z() : e.z();
            // Oracle call order: c0 = S-normal (V=0), c1 = S+normal (V=1), c2 = E+normal (V=1), c3 = E-normal (V=0).
            float sign = (c == 0 || c == 3) ? -1f : 1f;
            float off = corner.width() * BEAM_HALF_WIDTH_FACTOR * sign;
            float u = uOffset + (end == 0 ? 0f : BEAM_LENGTH_SPAN);
            float v = vBase + ((c == 1 || c == 2) ? vSpan : 0f);
            int vi = m.vertex(bx + sx * off, by + sy * off, bz + sz * off, u, v, col);
            if (base < 0) base = vi;
        }
        if (kind == FxBeamKind.CROSSED_STRIPS) {
            // second strip rotated 90 degrees about the beam axis (candidate topology, oracle pending)
            float tx = dx / dlen, ty = dy / dlen, tz = dz / dlen;
            float ox = sy * tz - sz * ty, oy = sz * tx - sx * tz, oz = sx * ty - sy * tx;
            int b2 = -1;
            for (int c = 0; c < 4; c++) {
                FxBeamCornerView corner = corners.get(c);
                int end = (c >> 1) & 1;
                int sideIdx = c & 1;
                float bx = end == 0 ? s.x() : e.x();
                float by = end == 0 ? s.y() : e.y();
                float bz = end == 0 ? s.z() : e.z();
                float sign = (c == 0 || c == 3) ? -1f : 1f;
                float off = corner.width() * BEAM_HALF_WIDTH_FACTOR * sign;
                float u = uOffset + (end == 0 ? 0f : BEAM_LENGTH_SPAN);
                float v = vBase + ((c == 1 || c == 2) ? vSpan : 0f);
                int vi = m.vertex(bx + ox * off, by + oy * off, bz + oz * off,
                        u, v, corner.color());
                if (b2 < 0) b2 = vi;
            }
            m.tri(b2, b2 + 2, b2 + 1);
            m.tri(b2 + 1, b2 + 2, b2 + 3);
        } else if (kind != FxBeamKind.CAMERA_FACING_STRIP) {
            diags.add(tag + ": unhandled beam kind " + kind);
            return;
        }
        // c0 = S+side, c1 = S-side, c2 = E+side, c3 = E-side; facing the camera
        m.tri(base, base + 2, base + 1);
        m.tri(base + 1, base + 2, base + 3);
    }

    private static float len(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
