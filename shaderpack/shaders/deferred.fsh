#version 130

// Hazes the sky the mod drew (its GLSL bypasses the pack) after the opaque frame and before the translucent
// terrain and clouds, then writes the frame to colortex0 and copies it to colortex4 for water reflections.
// It also draws the soft clouds and writes their alpha and distance to colortex7.
// It also shades DH terrain with screen-space shadows: haze and fog are in both the lit and the unlit colour,
// so far shadows fade by themselves.
// It also paints the Nether's and the End's sky.
// gbuffers programs cannot sample colortex0-3 in Angelica, and gbuffers_water may not read colortex0, which it draws into, so it reads this copy for water reflections instead.

#include "/lib/settings.glsl"
#if DEBUG_VIEW == 1 || DEBUG_VIEW == 2
/* RENDERTARGETS: 0,4,7,3 */
#else
/* RENDERTARGETS: 0,4,7 */
#endif
#include "/lib/hbm_params.glsl"
#include "/lib/color_mults.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"
#include "/lib/atmosphere.glsl"
#include "/lib/clouds.glsl"
#include "/lib/dimensions.glsl"
#ifdef SOFT_CLOUDS
#include "/lib/soft_clouds.glsl"
#endif

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
uniform mat4 dhProjectionInverse;
#endif
#if defined(DISTANT_HORIZONS) && defined(SCREEN_SHADOWS)
uniform sampler2D colortex2;
uniform mat4 dhProjection;
uniform float dhNearPlane;
uniform mat4 gbufferProjection;
uniform mat4 gbufferModelView;
uniform float viewWidth;
uniform float viewHeight;

const float SCREEN_SHADOW_LENGTH = 0.5; // ray length as a share of the pixel's distance
const float SCREEN_SHADOW_MAX_LENGTH = 1024.0; // blocks
const float SCREEN_SHADOW_THICKNESS = 0.03; // how thick an occluder is assumed, share of the distance, plus the step length
const float SCREEN_SHADOW_SOFTNESS = 0.01; // share of the distance, plus 1 block, over which a ray grazing an occluder goes from lit to shadowed

// View distance of whatever owns a pixel: vanilla geometry first, then LOD terrain. Sky and DH clouds are infinitely far.
float occluderDistance(ivec2 pixel) {
	float vanillaDepth = texelFetch(depthtex0, pixel, 0).r;
	if(vanillaDepth < 1.0) return viewDistance(gbufferProjection, vanillaDepth); // vanilla geometry
	if(texelFetch(colortex2, pixel, 0).a > 0.5) {
		float dhDepth = texelFetch(dhDepthTex0, pixel, 0).r;
		return viewDistance(dhProjection, dhDepth); // LOD terrain
	}
	return 1e9; // sky and DH clouds; cloud shadows are already in the lit programs
}

// Shadow of a DH terrain pixel found by marching towards the light across the depth buffers.
float screenShadow(vec2 uv, float dhDepth, ivec2 pixel) {
	vec4 v = dhProjectionInverse * vec4(vec3(uv, dhDepth) * 2.0 - 1.0, 1.0);
	vec3 start = v.xyz / v.w;
	float viewDist = -start.z;
	vec3 light = normalize(mat3(gbufferModelView) * hbmSunDirection());
	float rayLength = min(viewDist * SCREEN_SHADOW_LENGTH, SCREEN_SHADOW_MAX_LENGTH);
	float offset = 2.0 + 0.01 * viewDist; // LOD faces are coarse
	float jitter = fract(52.9829189 * fract(dot(vec2(pixel), vec2(0.06711056, 0.00583715))));
	float shadow = 0.0;
	float previous = offset;
	for(int i = 0; i < SCREEN_SHADOW_STEPS; i++) {
#if DEBUG_VIEW == 2
		debugWork += 1.0;
#endif
		float f = (float(i) + jitter) / float(SCREEN_SHADOW_STEPS);
		float t = offset + rayLength * f * f; // denser near the surface
		vec3 p = start + light * t;
		if(-p.z < dhNearPlane) break;
		vec4 clip = dhProjection * vec4(p, 1.0);
		vec2 suv = clip.xy / clip.w * 0.5 + 0.5;
		if(suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) break;
		float rayDist = -p.z;
		float behind = rayDist - occluderDistance(ivec2(suv * vec2(viewWidth, viewHeight)));
		if(behind > 0.0 && behind < SCREEN_SHADOW_THICKNESS * rayDist + (t - previous)) {
			float edge = smoothstep(0.0, 0.05, min(min(suv.x, suv.y), min(1.0 - suv.x, 1.0 - suv.y)));
			shadow = max(shadow, clamp(behind / (SCREEN_SHADOW_SOFTNESS * rayDist + 1.0), 0.0, 1.0) * edge);
			if(shadow >= 1.0) return 1.0;
		}
		previous = t;
	}
	return shadow;
}
#endif

in vec2 texcoord;

void main() {
	vec4 color = texture(colortex0, texcoord);
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	float vanillaDepth = texelFetch(depthtex0, pixel, 0).r;
	bool sky = vanillaDepth >= 1.0;
#ifdef DISTANT_HORIZONS
	float dhDepth = texelFetch(dhDepthTex0, pixel, 0).r;
	sky = sky && dhDepth >= 1.0;
#endif
	// The sky-haze ray, reused as the world ray of the soft clouds.
	vec4 v = gbufferProjectionInverse * vec4(texcoord * 2.0 - 1.0, 1.0, 1.0);
	vec3 dir = normalize(mat3(gbufferModelViewInverse) * (v.xyz / v.w));
	if(sky) {
		// The Nether's void and the End's sky are BountifulStars' flat colours (the End's with its stars), not vanilla's End texture.
		if(hbmNether()) {
			color.rgb = netherColor();
		} else if(hbmEnd()) {
			color.rgb = encodeHdr(toLinear(endSkyColor() + endStars(dir)));
		} else {
			color.rgb = encodeHdr(decodeHdr(color.rgb) * toLinear(atmColorMult()));
			color.rgb = applySkyHaze(color.rgb, dir, hazeDensity(), hazeGlow(celestialLight()), hbmSunDirection());
		}
	}
#ifdef SOFT_CLOUDS
	float sceneDist = 1e9;
	if(vanillaDepth < 1.0) {
		vec4 geometry = gbufferProjectionInverse * vec4(texcoord * 2.0 - 1.0, vanillaDepth * 2.0 - 1.0, 1.0);
		sceneDist = length(geometry.xyz / geometry.w);
	}
#ifdef DISTANT_HORIZONS
	else if(dhDepth < 1.0) {
		vec4 lod = dhProjectionInverse * vec4(texcoord * 2.0 - 1.0, dhDepth * 2.0 - 1.0, 1.0);
		sceneDist = length(lod.xyz / lod.w);
	}
#endif
#endif
#if defined(DISTANT_HORIZONS) && defined(SCREEN_SHADOWS)
	// Vanilla geometry already has shadow map shadows; LOD terrain beyond it gets a screen-space pass.
	if(!sky && vanillaDepth >= 1.0) {
		vec4 noSun = texelFetch(colortex2, pixel, 0);
		if(noSun.a > 0.5) {
			vec3 difference = abs(color.rgb - noSun.rgb);
			// Direct light reaches the pixel, otherwise there is nothing to shade.
			if(!hbmProfileOff(HBM_PROFILE_SCREEN_SHADOWS) && max(max(difference.r, difference.g), difference.b) > 0.002) {
				color.rgb = encodeHdr(mix(decodeHdr(color.rgb), decodeHdr(noSun.rgb), screenShadow(texcoord, dhDepth, pixel)));
			}
		}
	}
#endif
#ifdef SOFT_CLOUDS
	// colortex0 holds display-space colour like the old cloud geometry wrote, so the mix is the same blend the GPU did.
	float cloudDist;
	vec4 clouds;
	if(hbmProfileOff(HBM_PROFILE_CLOUDS)) {
		// Same as when softClouds finds no cloud.
		clouds = vec4(0.0);
		cloudDist = 0.0;
	} else {
		clouds = softClouds(dir, sceneDist, cloudDist);
	}
	color.rgb = mix(color.rgb, clouds.rgb, clouds.a);
#endif
	gl_FragData[0] = color;
	gl_FragData[1] = color;
#ifdef SOFT_CLOUDS
	gl_FragData[2] = vec4(clouds.a, cloudDist, 0.0, 1.0);
#else
	gl_FragData[2] = vec4(0.0);
#endif
#if DEBUG_VIEW == 1
	gl_FragData[3] = vec4(debugWork / float(SOFT_CLOUD_MAX_CELLS), 0.0, 0.0, 1.0);
#elif DEBUG_VIEW == 2
	gl_FragData[3] = vec4(debugWork / float(SCREEN_SHADOW_STEPS), 0.0, 0.0, 1.0);
#endif
}
