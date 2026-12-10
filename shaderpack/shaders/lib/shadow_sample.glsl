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

// Share of light reaching the point, 0..1. shadowPos comes from shadowSpace (normal offset already applied),
// radius is the edge blur in blocks, cosTheta is the receiver angle to the light (1 when it has no normal).
float sampleShadow(vec3 shadowPos, float radius, float cosTheta) {
	float tanTheta = min(sqrt(max(1.0 - cosTheta * cosTheta, 0.0)) / max(cosTheta, 0.05), 4.0);
	// Filter taps away from the centre sit higher on a sloped receiver, raise the reference depth to match.
	float depth = shadowPos.z * 0.5 + 0.5 - (SHADOW_BIAS + radius * tanTheta) / (2.0 * SHADOW_DEPTH_RANGE);

	float angle = shadowNoise() * 6.2831853;
	mat2 rotation = mat2(cos(angle), sin(angle), -sin(angle), cos(angle));

	int samples = hbmProfileOff(HBM_PROFILE_SHADOW_FILTER) ? 1 : SHADOW_SAMPLES;
	float lit = 0.0;
	for(int i = 0; i < samples; i++) {
#if DEBUG_VIEW == 4
		debugWork += 1.0;
#endif
		float r = sqrt((float(i) + 0.5) / float(SHADOW_SAMPLES));
		float a = float(i) * 2.3999632; // golden angle, a Vogel disk
		vec2 offset = rotation * vec2(cos(a), sin(a)) * r * radius / shadowDistance;
		vec2 uv = shadowDistort(shadowPos.xy + offset) * 0.5 + 0.5;
		lit += texture(shadowtex1, vec3(uv, depth));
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
