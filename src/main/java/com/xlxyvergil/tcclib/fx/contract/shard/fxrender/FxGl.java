package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

/**
 * Numeric OpenGL / GLSL enum values used by the fx-render backend. These are the public Khronos
 * registry constants (stable across OpenGL 3.2+ core contexts); they are declared here so the
 * backend only talks to the game through its already verified {@code GlStateManager} wrappers and
 * does not add any new third-party class import.
 */
final class FxGl {

    private FxGl() {
    }

    /** Internal failure carrier for shader/target initialization on the render thread. */
    static final class Failure extends RuntimeException {
        Failure(String message) {
            super(message);
        }
    }

    static final int FALSE = 0;
    static final int TRUE = 1;

    // primitives / buffers
    static final int TRIANGLES = 0x0004;
    static final int FLOAT = 0x1406;
    static final int UNSIGNED_BYTE = 0x1401;
    static final int UNSIGNED_INT = 0x1405;
    static final int ARRAY_BUFFER = 0x8892;
    static final int ELEMENT_ARRAY_BUFFER = 0x8893;
    static final int STREAM_DRAW = 0x88E0;
    static final int STATIC_DRAW = 0x88E4;
    static final int DYNAMIC_DRAW = 0x88E8;

    // shaders / programs
    static final int FRAGMENT_SHADER = 0x8B30;
    static final int VERTEX_SHADER = 0x8B31;
    static final int COMPILE_STATUS = 0x8B81;
    static final int LINK_STATUS = 0x8B82;
    static final int INFO_LOG_LENGTH = 0x8B84;
    static final int CURRENT_PROGRAM = 0x8B8D;

    // fixed function state
    static final int BLEND = 0x0BE2;
    static final int DEPTH_TEST = 0x0B71;
    static final int CULL_FACE = 0x0B44;
    static final int LESS = 0x0201;
    static final int LEQUAL = 0x0203;
    static final int ALWAYS = 0x0207;
    static final int SRC_ALPHA = 0x0302;
    static final int ONE = 1;
    static final int ONE_MINUS_SRC_ALPHA = 0x0303;
    static final int FUNC_ADD = 0x8006;
    static final int COLOR_BUFFER_BIT = 0x4000;
    static final int DEPTH_BUFFER_BIT = 0x0100;
    static final int SCISSOR_TEST = 0x0C11;
    static final int POLYGON_OFFSET_FILL = 0x8037;

    // textures
    static final int TEXTURE_2D = 0x0DE1;
    static final int TEXTURE0 = 0x84C0;
    static final int TEXTURE1 = 0x84C1;
    static final int TEXTURE2 = 0x84C2;
    static final int TEXTURE_MAG_FILTER = 0x2800;
    static final int TEXTURE_MIN_FILTER = 0x2801;
    static final int TEXTURE_WRAP_S = 0x2802;
    static final int TEXTURE_WRAP_T = 0x2803;
    static final int TEXTURE_BINDING_2D = 0x8069;
    static final int NEAREST = 0x2600;
    static final int LINEAR = 0x2601;
    static final int CLAMP_TO_EDGE = 0x812F;
    static final int REPEAT = 0x2901;
    static final int RGBA = 0x1908;
    static final int RGBA8 = 0x8058;
    static final int RGBA16F = 0x881A;
    static final int DEPTH_COMPONENT24 = 0x81A6;
    static final int UNPACK_ALIGNMENT = 0x0CF5;
    static final int PACK_ALIGNMENT = 0x0D05;

    // framebuffers
    static final int FRAMEBUFFER = 0x8D40;
    static final int READ_FRAMEBUFFER = 0x8CA8;
    static final int DRAW_FRAMEBUFFER = 0x8CA9;
    static final int FRAMEBUFFER_BINDING = 0x8CA6;
    static final int COLOR_ATTACHMENT0 = 0x8CE0;
    static final int DEPTH_ATTACHMENT = 0x8D00;
    static final int FRAMEBUFFER_COMPLETE = 0x8CD5;

    // GL queries / additional state
    static final int BLEND_SRC_RGB = 0x80C9;
    static final int BLEND_DST_RGB = 0x80C8;
    static final int BLEND_SRC_ALPHA = 0x80CB;
    static final int BLEND_DST_ALPHA = 0x80CA;
    static final int BLEND_EQUATION_RGB = 0x8009;
    static final int BLEND_EQUATION_ALPHA = 0x883D;
    static final int DEPTH_WRITEMASK = 0x0B72;
    static final int DEPTH_FUNC = 0x0B74;
    static final int CULL_FACE_MODE = 0x0B45;
    static final int COLOR_WRITEMASK = 0x0C23;
    static final int COLOR_LOGIC_OP = 0x0BF2;
    static final int ACTIVE_TEXTURE = 0x84E0;
    static final int READ_FRAMEBUFFER_BINDING = 0x8CAA;
    static final int DRAW_FRAMEBUFFER_BINDING = 0x8CA6;
    static final int ELEMENT_ARRAY_BUFFER_BINDING = 0x8895;

    static final int VIEWPORT = 0x0BA2;
    static final int SCISSOR_BOX = 0x0C10;

    // misc queries
    static final int VERTEX_ARRAY_BINDING = 0x85B5;
    static final int ARRAY_BUFFER_BINDING = 0x8894;
    static final int MAX_TEXTURE_SIZE = 0x0D33;
}
