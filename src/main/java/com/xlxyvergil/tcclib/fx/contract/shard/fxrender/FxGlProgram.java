package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.mojang.blaze3d.platform.GlStateManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One compiled GLSL 150 core program owned by fx-render. Compiled/linked through the already
 * verified {@code GlStateManager} wrappers with fixed attribute bindings; uniform locations are
 * cached once at creation so no per-frame compilation or lookup happens.
 */
final class FxGlProgram {

    final int id;
    final String label;
    private final Map<String, Integer> uniforms = new HashMap<>();
    private final FloatBuffer f1 = direct(1);
    private final FloatBuffer f2 = direct(2);
    private final FloatBuffer f4 = direct(4);
    private final FloatBuffer m16 = direct(16);

    private FxGlProgram(int id, String label) {
        this.id = id;
        this.label = label;
    }

    private static FloatBuffer direct(int capacity) {
        return ByteBuffer.allocateDirect(capacity * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    static FxGlProgram compile(String label, String vertexSource, String fragmentSource, String[] attribNames) {
        int vs = compileShader(label + ".vsh", FxGl.VERTEX_SHADER, vertexSource);
        int fs = compileShader(label + ".fsh", FxGl.FRAGMENT_SHADER, fragmentSource);
        int program = GlStateManager.glCreateProgram();
        if (program == 0) {
            GlStateManager.glDeleteShader(vs);
            GlStateManager.glDeleteShader(fs);
            throw new FxGl.Failure("glCreateProgram failed for " + label);
        }
        GlStateManager.glAttachShader(program, vs);
        GlStateManager.glAttachShader(program, fs);
        for (int i = 0; i < attribNames.length; i++) {
            GlStateManager._glBindAttribLocation(program, i, attribNames[i]);
        }
        GlStateManager.glLinkProgram(program);
        int linked = GlStateManager.glGetProgrami(program, FxGl.LINK_STATUS);
        String log = safeLog(GlStateManager.glGetProgramInfoLog(program, 8192));
        GlStateManager.glDeleteShader(vs);
        GlStateManager.glDeleteShader(fs);
        if (linked == 0) {
            GlStateManager.glDeleteProgram(program);
            throw new FxGl.Failure("GLSL link failed for " + label + ": " + log);
        }
        return new FxGlProgram(program, label);
    }

    private static int compileShader(String name, int type, String source) {
        int shader = GlStateManager.glCreateShader(type);
        if (shader == 0) throw new FxGl.Failure("glCreateShader failed for " + name);
        GlStateManager.glShaderSource(shader, List.of(source));
        GlStateManager.glCompileShader(shader);
        int ok = GlStateManager.glGetShaderi(shader, FxGl.COMPILE_STATUS);
        if (ok == 0) {
            String log = safeLog(GlStateManager.glGetShaderInfoLog(shader, 8192));
            GlStateManager.glDeleteShader(shader);
            throw new FxGl.Failure("GLSL compile failed for " + name + ": " + log);
        }
        return shader;
    }

    private static String safeLog(String s) {
        return s == null ? "(no log)" : s.trim();
    }

    void use() {
        GlStateManager._glUseProgram(id);
    }

    private int loc(String name) {
        Integer i = uniforms.get(name);
        if (i == null) {
            i = GlStateManager._glGetUniformLocation(id, name);
            uniforms.put(name, i);
        }
        return i;
    }

    void u1i(String name, int v) {
        int l = loc(name);
        if (l >= 0) GlStateManager._glUniform1i(l, v);
    }

    void u1f(String name, float v) {
        int l = loc(name);
        if (l < 0) return;
        f1.clear();
        f1.put(0, v);
        f1.position(0).limit(1);
        GlStateManager._glUniform1(l, f1);
    }

    void u2f(String name, float x, float y) {
        int l = loc(name);
        if (l < 0) return;
        f2.clear();
        f2.put(0, x);
        f2.put(1, y);
        f2.position(0).limit(2);
        GlStateManager._glUniform2(l, f2);
    }

    void u3f(String name, float x, float y, float z) {
        int l = loc(name);
        if (l < 0) return;
        f4.clear();
        f4.put(0, x);
        f4.put(1, y);
        f4.put(2, z);
        f4.put(3, 0f);
        f4.position(0).limit(3);
        GlStateManager._glUniform3(l, f4);
    }

    void u4f(String name, float x, float y, float z, float w) {
        int l = loc(name);
        if (l < 0) return;
        f4.clear();
        f4.put(0, x);
        f4.put(1, y);
        f4.put(2, z);
        f4.put(3, w);
        f4.position(0).limit(4);
        GlStateManager._glUniform4(l, f4);
    }

    void mat4(String name, float[] columnMajor16) {
        int l = loc(name);
        if (l < 0) return;
        m16.clear();
        m16.put(columnMajor16, 0, 16);
        m16.position(0).limit(16);
        GlStateManager._glUniformMatrix4(l, false, m16);
    }

    void delete() {
        GlStateManager.glDeleteProgram(id);
    }
}
