$input v_clipPosition, v_worldPosition, v_color0, v_ditheringAndMaskTinting, v_fog, v_lightmapUV, v_texcoord0, v_worldPos

#include <bgfx_shader.sh>
#include <MinecraftRenderer.Materials/DitherUtil.dragonh>

uniform vec4 FogColor;
uniform vec4 DitherParams;
uniform vec4 DitherParams2[3];
uniform vec4 ViewPositionAndTime;
uniform vec4 FogAndDistanceControl;

SAMPLER2D_AUTOREG(s_MatTexture);
SAMPLER2D_AUTOREG(s_LightMapTexture);
#if defined(SEASONS)
SAMPLER2D_AUTOREG(s_SeasonsTexture);
#endif

vec3 ACESFilm(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x*(a*x+b))/(x*(c*x+d)+e), 0.0, 1.0);
}

vec3 colormap(vec3 xc) {
    vec3 x = ACESFilm(xc);
    float luminance = dot(x, vec3(0.2126,0.7152,0.0722)); //luminance
    vec3 c = x / (x + 1.0); //Color Compression
    x = (mix(x / (luminance + 1.4), c, c) * 2.5); //Color Mixing & Exposure
    x = mix(vec3(luminance), x, 1.8); //Saturation
    return x * 0.7;
}

void main() {
    vec4 toki;
    toki.x = pow(max(min(1.0 - FogColor.r * 1.2, 1.0), 0.0), 0.4);
    toki.y = pow(max(min(1.0 - FogColor.r * 1.5, 1.0), 0.0), 1.2);
    toki.z = max(FogColor.r - FogColor.b, 0.0);
    toki.w = mix(smoothstep(0.66, 0.3, FogAndDistanceControl.x), 0.0, step(FogAndDistanceControl.x, 0.0));
  
#if defined(DEPTH_ONLY) || defined(DEPTH_ONLY_OPAQUE) || defined(DEPTH_ONLY_ALPHA_TEST)
    #if defined(ALPHA_TEST)
    vec4 diffuse = texture2D(s_MatTexture, v_texcoord0);
    if (diffuse.a < 0.5) {
        discard;
    }
    #endif
    gl_FragColor = vec4_splat(0.0);
    return;
#else

    vec4 diffuse = texture2D(s_MatTexture, v_texcoord0);

#if defined(ALPHA_TEST)
    bool ditherDiscard = false;
    #if defined(DITHERING)
    if (v_ditheringAndMaskTinting.x > 0.5) {
        ditherDiscard = evaluateDitherDiscard(v_clipPosition, v_worldPosition.xyz, ViewPositionAndTime.xyz, u_view, DitherParams, DitherParams2[2]);
    }
    #endif
    if (ditherDiscard || diffuse.a < 0.5) {
        discard;
    }
#endif

#if defined(SEASONS)
    diffuse.rgb *= mix(vec3_splat(1.0), texture2D(s_SeasonsTexture, v_color0.xy).rgb * 2.0, v_color0.b);
    diffuse.rgb *= v_color0.a;
    diffuse.a = 1.0;
#else
    if (v_ditheringAndMaskTinting.y > 0.5) {
        diffuse.rgb = mix(diffuse.rgb, diffuse.rgb * v_color0.rgb, diffuse.a) * v_color0.a;
        diffuse.a = 1.0;
    } else {
        diffuse.rgb *= v_color0.rgb;
        #if !defined(TRANSPARENT)
            diffuse.a = 1.0;
        #else
            diffuse.a *= v_color0.a;
        #endif
    }
#endif

#if defined(TRANSPARENT) && defined(DITHERING)
    if (v_ditheringAndMaskTinting.x > 0.5) {
        if (evaluateDitherDiscard(v_clipPosition, v_worldPosition.xyz, ViewPositionAndTime.xyz, u_view, DitherParams, DitherParams2[2])) {
            diffuse.a = 0.0;
        }
    }
#endif

    diffuse.rgb *= texture2D(s_LightMapTexture, v_lightmapUV).rgb;
    
    vec3 lightmap = mix(vec3(0.82,0.98,1.02), vec3(0.3,0.4,0.6), toki.y);
    lightmap = mix(lightmap, vec3(0.35,0.45,0.65), toki.z);
    lightmap = mix(lightmap, vec3(0.5), toki.w);
    
    vec3 torchlight = (vec3(1.0,0.4,0.0) * pow(v_lightmapUV.x, 15.0) * 4.0);
    
    highp vec3 shadowmap = vec3(0.7,0.75,0.8);
    shadowmap = mix(shadowmap, vec3(1.0), max(pow(v_lightmapUV.x, 8.0), (1.0 - v_lightmapUV.y)));
    shadowmap = mix(vec3(1.0), shadowmap, smoothstep(1.005, 0.985, v_lightmapUV.y));
    
    diffuse.rgb *= lightmap * shadowmap + torchlight;
    
    diffuse.rgb = colormap(diffuse.rgb);
    
    diffuse.rgb = mix(diffuse.rgb, FogColor.rgb, v_fog.a);

    gl_FragColor = diffuse;
#endif
}
