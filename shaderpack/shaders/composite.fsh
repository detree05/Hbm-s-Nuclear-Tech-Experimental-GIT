#version 130

// Adds the Nether smoke and the End beams to the frame and writes the result to colortex0.
// Then builds the bloom input from the finished frame (linear HDR, with the log luminance in alpha for the exposure meter); composite1 reads it with mipmaps.
// Sky pixels are capped for bloom so the stars and planets the mod draws stay points of light instead of blooming like lamps.
// It also passes final the bloom weight in colortex0's alpha (in the Nether growing with distance).

#include "/lib/settings.glsl"
#if DEBUG_VIEW == 5
/* RENDERTARGETS: 0,5,3 */
#else
/* RENDERTARGETS: 0,5 */
#endif
#include "/lib/hbm_params.glsl"
#include "/lib/color_mults.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"
#if defined(SHADOWS) && defined(END_BEAMS)
#include "/lib/shadow.glsl"
#define END_BEAMS_SHADOWED
uniform sampler2D shadowtex0; // plain depth: shadowHardwareFiltering0 is false
#endif
#include "/lib/dimensions.glsl"

const float SKY_BLOOM_MAX = 1.0; // brightest HDR the sky the mod draws (stars, planets) gives to bloom: they are points of light, not lamps; the sun brings its own flare

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
#if defined(NETHER_SMOKE) || defined(END_BEAMS)
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
#endif
#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
#if defined(NETHER_SMOKE) || defined(END_BEAMS)
uniform mat4 dhProjectionInverse;
#endif
#endif

in vec2 texcoord;

void main() {
	vec4 frame = texture(colortex0, texcoord);
	vec3 hdr = decodeHdr(frame.rgb);
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	float vanillaDepth = texelFetch(depthtex0, pixel, 0).r;
	bool sky = vanillaDepth >= 1.0;
#ifdef DISTANT_HORIZONS
	float dhDepth = texelFetch(dhDepthTex0, pixel, 0).r;
	sky = sky && dhDepth >= 1.0;
#endif
#if defined(NETHER_SMOKE) || defined(END_BEAMS)
	float sceneDist = 1e9;
	if(vanillaDepth < 1.0) {
		vec4 geometry = gbufferProjectionInverse * vec4(texcoord * 2.0 - 1.0, vanillaDepth * 2.0 - 1.0, 1.0);
		sceneDist = length(geometry.xyz / geometry.w);
	}
#ifdef DISTANT_HORIZONS
	if(vanillaDepth >= 1.0 && dhDepth < 1.0) {
		vec4 lod = dhProjectionInverse * vec4(texcoord * 2.0 - 1.0, dhDepth * 2.0 - 1.0, 1.0);
		sceneDist = length(lod.xyz / lod.w);
	}
#endif
	vec4 v = gbufferProjectionInverse * vec4(texcoord * 2.0 - 1.0, 1.0, 1.0);
	vec3 dir = normalize(mat3(gbufferModelViewInverse) * (v.xyz / v.w));
#endif
	// Final reads its bloom weight from colortex0's alpha.
	frame.a = BLOOM_STRENGTH;
#ifdef NETHER_SMOKE
	// Mixed in BountifulStars' display-like units like it does, before its conversion to linear.
	if(hbmNether() && isEyeInWater == 0 && !hbmProfileOff(HBM_PROFILE_DIMENSION_FX)) {
		vec4 smoke = netherSmoke(dir, sceneDist);
		if(smoke.a > 0.0) {
			hdr = toLinear(mix(toDisplay(hdr), smoke.rgb, smoke.a));
			frame.rgb = encodeHdr(hdr);
		}
	}
#endif
#ifdef END_BEAMS
	// Added in linear light like BountifulStars, dimmed under water, none in lava.
	if(hbmEnd() && isEyeInWater != 2 && !hbmProfileOff(HBM_PROFILE_DIMENSION_FX)) {
		vec3 beams = endBeams(dir, sceneDist, sky);
		if(isEyeInWater == 1) beams *= pow(vec3(0.80, 0.87, 0.97) * 0.55, vec3(2.0));
		hdr += beams * END_BEAM_STRENGTH;
		frame.rgb = encodeHdr(hdr);
	}
#endif
	vec3 bloom = sky ? min(hdr, vec3(SKY_BLOOM_MAX)) : hdr;
#ifdef NETHER_SMOKE
	if(hbmNether() && isEyeInWater == 0 && !hbmProfileOff(HBM_PROFILE_DIMENSION_FX)) {
		bloom *= netherBloomBoost(sceneDist);
		frame.a = netherBloomWeight(sceneDist);
	}
#endif
	gl_FragData[0] = frame;
	gl_FragData[1] = vec4(bloom, log2(max(luminance(hdr), 1e-4)));
#if DEBUG_VIEW == 5
	gl_FragData[2] = vec4(debugWork / float(NETHER_SMOKE_MAX_STEPS), 0.0, 0.0, 1.0);
#endif
}
