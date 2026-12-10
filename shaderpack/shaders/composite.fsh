#version 130

/* RENDERTARGETS: 5 */

// Linear HDR of the finished frame for bloom, with the log luminance in alpha for the exposure meter; composite1 reads it with mipmaps.
// Sky pixels are capped for bloom so the stars and planets the mod draws stay points of light instead of blooming like lamps.

#include "/lib/settings.glsl"
#include "/lib/hbm_params.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"

const float SKY_BLOOM_MAX = 1.0; // brightest HDR the sky the mod draws (stars, planets) gives to bloom: they are points of light, not lamps; the sun brings its own flare

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
#endif

in vec2 texcoord;

void main() {
	vec3 hdr = decodeHdr(texture(colortex0, texcoord).rgb);
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	bool sky = texelFetch(depthtex0, pixel, 0).r >= 1.0;
#ifdef DISTANT_HORIZONS
	sky = sky && texelFetch(dhDepthTex0, pixel, 0).r >= 1.0;
#endif
	vec3 bloom = sky ? min(hdr, vec3(SKY_BLOOM_MAX)) : hdr;
	gl_FragData[0] = vec4(bloom, log2(max(luminance(hdr), 1e-4)));
}
