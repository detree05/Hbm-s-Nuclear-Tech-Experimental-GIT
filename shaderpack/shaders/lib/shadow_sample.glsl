/*
 * Shadow map lookups for lit fragments.
 * Needs /lib/settings.glsl first and, unless NO_SHADOW_MAP, /lib/shadow.glsl.
 */

// Interleaved gradient noise, a stable per-pixel rotation of the filter disk.
float shadowNoise() {
	return fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
}

#ifndef NO_SHADOW_MAP

uniform sampler2DShadow shadowtex1; // opaque casters only, hardware depth compare
uniform sampler2D shadowtex0; // shadowtex1 plus water, plain depth

#define SHADOW_BIAS 0.03 // depth bias in blocks

#ifdef PIXELATED_SHADOWS
const float BS_SHADOW_DISTORTION = 1.0 - 25.6 / shadowDistance; // BountifulStars' shadowMapBias
// Screen-space step to the centre of the texture pixel under the fragment.
vec3 pixelatedShadowPos(vec3 shadowPos, vec2 uv, vec2 texels) {
	texels /= SHADOW_PIXEL_SIZE;
	vec2 dUV = (floor(uv * texels) + 0.5) / texels - uv;
	vec2 dx = dFdx(uv);
	vec2 dy = dFdy(uv);
	float det = dx.x * dy.y - dy.x * dx.y;
	if(det == 0.0) return shadowPos;
	vec2 st = vec2(dUV.x * dy.y - dUV.y * dy.x, dUV.y * dx.x - dUV.x * dx.y) / det;
	vec3 limit = vec3(vec2(1.0 / shadowDistance), 1.0 / SHADOW_DEPTH_RANGE);
	return shadowPos + clamp(dFdx(shadowPos) * st.x + dFdy(shadowPos) * st.y, -limit, limit);
}
#endif

// Share of light reaching the point, 0..1. shadowPos comes from shadowSpace (normal offset already applied),
// radius is the edge blur in blocks (BountifulStars' map units with PIXELATED_SHADOWS),
// cosTheta is the receiver angle to the light (1 when it has no normal).
float sampleShadow(vec3 shadowPos, float radius, float cosTheta) {
#ifdef PIXELATED_SHADOWS
	float f = shadowDistortFactor(shadowPos.xy, BS_SHADOW_DISTORTION);
	vec2 q = shadowPos.xy / f;
	float reach = 2.0 * radius * shadowDistance * f * f / (1.0 - BS_SHADOW_DISTORTION);
#else
	float angle = shadowNoise() * 6.2831853;
	mat2 rotation = mat2(cos(angle), sin(angle), -sin(angle), cos(angle));
	float reach = radius;
#endif
	float tanTheta = min(sqrt(max(1.0 - cosTheta * cosTheta, 0.0)) / max(cosTheta, 0.05), 4.0);
	// Filter taps away from the centre sit higher on a sloped receiver, raise the reference depth to match.
	float depth = shadowPos.z * 0.5 + 0.5 - (SHADOW_BIAS + reach * tanTheta) / (2.0 * SHADOW_DEPTH_RANGE);

	int samples = hbmProfileOff(HBM_PROFILE_SHADOW_FILTER) ? 1 : SHADOW_SAMPLES;
	float lit = 0.0;
	for(int i = 0; i < samples; i++) {
#if DEBUG_VIEW == 4
		debugWork += 1.0;
#endif
		float a = float(i) * 2.3999632; // golden angle, a Vogel disk
		vec2 dir = vec2(cos(a), sin(a));
#ifdef PIXELATED_SHADOWS
		vec2 tq = q + (float(i) + 0.5) / float(samples) * 2.0 * radius * dir;
		vec2 p = shadowUndistort(tq, BS_SHADOW_DISTORTION);
#else
		vec2 p = shadowPos.xy + rotation * dir * sqrt((float(i) + 0.5) / float(SHADOW_SAMPLES)) * radius / shadowDistance;
#endif
		lit += texture(shadowtex1, vec3(shadowDistort(p) * 0.5 + 0.5, depth));
	}

	return lit / float(samples);
}

// Blocks of water between the point and the light, 0 when none. shadowtex0 holds the nearest occluder
// including water; if shadowtex1 is still clear at that depth, the occluder is water.
float waterAlongLight(vec3 shadowPos) {
	vec2 uv = shadowDistort(shadowPos.xy) * 0.5 + 0.5;
	float d0 = texture(shadowtex0, uv).r;
#if DEBUG_VIEW == 4
	debugWork += 1.0;
#endif
	float ref = shadowPos.z * 0.5 + 0.5 - SHADOW_BIAS / (2.0 * SHADOW_DEPTH_RANGE);
	if(d0 >= ref) return 0.0;
#if DEBUG_VIEW == 4
	debugWork += 1.0;
#endif
	if(texture(shadowtex1, vec3(uv, d0 + 1.0 / (2.0 * SHADOW_DEPTH_RANGE))) > 0.5) {
		return (ref - d0) * 2.0 * SHADOW_DEPTH_RANGE;
	}
	return 0.0;
}

// 0 inside the map, 1 at and past its edge.
float shadowFade(vec3 shadowPos) {
	return smoothstep(0.8, 0.95, max(max(abs(shadowPos.x), abs(shadowPos.y)), abs(shadowPos.z)));
}

#endif
