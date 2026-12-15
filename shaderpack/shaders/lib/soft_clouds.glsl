/*
 * Soft clouds of SOFT_CLOUDS: the cloud layers the mod reports, walked cell by cell over the map as
 * rounded volumes. The ray takes the first point where it enters each layer's cloud and shades that
 * one point from its height and two samples of the map towards the light, then shades and fades it
 * into the sky; deferred composites the layers over the frame.
 * Unlike BountifulStars the cloud keeps its own shading and only fades into the sky towards the far
 * end of the range and towards the sun; its light is white by day and warm only near sunset.
 * The walk is deterministic: cell walls and the slab top and bottom are hit exactly, a reachable cell is
 * sampled at fixed fractions of it and the first crossing is refined by bisection. The chord the ray
 * keeps inside the cloud over one march step sets how solid the hit's silhouette is.
 * Inside a layer the walk starts a sample step from the camera, leaving a small clear zone, and geometry
 * takes only part of the cloud's alpha so the ground shows through.
 * Needs /lib/settings.glsl, /lib/hbm_params.glsl, /lib/fog.glsl, /lib/light.glsl,
 * /lib/atmosphere.glsl and /lib/clouds.glsl first. Deferred only.
 */

#if CLOUD_QUALITY == 0
const int SOFT_CLOUD_MAX_CELLS = 64; // most map cells walked per layer along one ray
const int SOFT_CLOUD_CELL_SAMPLES = 4; // samples along the part of a ray inside one walked cell
const int SOFT_CLOUD_REFINE = 3; // bisection steps that refine the first crossing found in a cell
const int SOFT_CLOUD_EDGE_SAMPLES = 3; // samples past the hit that measure how solid its silhouette is
#elif CLOUD_QUALITY == 1
const int SOFT_CLOUD_MAX_CELLS = 96;
const int SOFT_CLOUD_CELL_SAMPLES = 6;
const int SOFT_CLOUD_REFINE = 4;
const int SOFT_CLOUD_EDGE_SAMPLES = 4;
#else
const int SOFT_CLOUD_MAX_CELLS = 128;
const int SOFT_CLOUD_CELL_SAMPLES = 8;
const int SOFT_CLOUD_REFINE = 6;
const int SOFT_CLOUD_EDGE_SAMPLES = 6;
#endif
const float SOFT_CLOUD_HEIGHT = 0.6; // cloud height as a share of the map cell
const float SOFT_CLOUD_ROUNDNESS = 0.125; // half-width of the blend across a cell border as a share of the cell: lower keeps edges straighter and corners sharper
const float SOFT_CLOUD_LIGHT_STEP = 0.08; // share of a cell between the map samples towards the light
const float SOFT_CLOUD_SUN = 1.3; // clouds take 1.3 times the light, like BountifulStars
const float SOFT_CLOUD_SUN_SKY = 0.5; // share of the sky colour, with its sun glare, clouds take near the sun
const vec3 SOFT_CLOUD_NIGHT_SKY = vec3(0.07, 0.14, 0.24); // night sky colour the clouds fade into, on top of the mod's sky colour
const float SOFT_CLOUD_FAR = 4000.0; // horizontal range of the clouds in blocks; under DISTANT_HORIZONS at least the render distance
const float SOFT_CLOUD_FOG_LIFT = 32.0; // blocks added to the horizontal distance for the mod's GL fog, so overhead clouds stay faintly visible in thick air
const float SOFT_CLOUD_BASE_GREY = 0.5; // share of the sky light's colour the cloud bottoms lose by day, so they read grey instead of sky blue
const float SOFT_CLOUD_BASE_SKY = 1.15; // day cloud bottoms' luminance as a multiple of the sky's, so they stay brighter than the sky
const float SOFT_CLOUD_BORDER_SKY = 0.7; // skyFade from which geometry deep in the border fog counts as sky
const float SOFT_CLOUD_STEP_SIZE = 8.0; // blocks a long span is walked with per step, so the near clear zone is about this deep
const float SOFT_CLOUD_MIN_STEPS = 12.0; // fewest steps a layer's span is walked with, so a thin slab still gets covered

// Coverage of the cloud map at a world position minus the shape's threshold: inside the cloud when positive.
float softCloudShape(vec3 worldPos, vec4 layer, float centre, float halfHeight, float cell, vec2 period, ivec2 size) {
	float h = abs(worldPos.y - centre) / halfHeight;
	if(h > 1.0) return -1.0;
	float c = cloudCoverage((worldPos.xz - layer.xy * period) / cell, size, SOFT_CLOUD_ROUNDNESS);
	// A cell needs more coverage the further it is from the middle; the eighth power gives a flat top and bottom.
	float threshold = 0.25 + 0.5 * pow(h, 8.0);
	return c - threshold;
}

// The bottom and the inside of the footprint stay sky-lit, the top and the rims towards the light take sunlight.
// The result is in BountifulStars' display-like units like shadeLight's mix; the caller turns it into HDR.
vec3 softCloudShade(vec3 base, vec3 pHit, vec4 layer, float centre, float halfHeight, float cell, vec2 period, ivec2 size, vec3 dir, vec3 lightDir, vec3 cloudLight, vec3 skyLight, float shadowTime) {
	vec3 f = dayFactors();
	float up = pow(clamp((pHit.y - (centre - halfHeight)) / (2.0 * halfHeight), 0.0, 1.0), 0.8); // 0 bottom, 1 top
	float occlusion = 1.0 - up * up;
	vec2 lightStep = lightDir.xz * (SOFT_CLOUD_LIGHT_STEP * cell * shadowTime);
	float c1 = cloudCoverage((pHit.xz + lightStep * 1.5 - layer.xy * period) / cell, size, SOFT_CLOUD_ROUNDNESS);
	float c2 = cloudCoverage((pHit.xz + lightStep * 2.0 - layer.xy * period) / cell, size, SOFT_CLOUD_ROUNDNESS);
	float light = 2.0 - (c1 + c2) * occlusion;
	float shade = (max(dot(dir, lightDir), 0.0) * shadowTime * 0.25 + 0.5 * up + 0.08) * light;
	vec3 ambient = skyLight * (f.x * (0.55 + 0.17 * f.z) + 0.35);
	// By day the bottoms lose the sky's blue and take a brightness set by the sky's own.
	vec3 dayAmbient = mix(ambient, vec3(luminance(ambient)), SOFT_CLOUD_BASE_GREY);
	dayAmbient *= SOFT_CLOUD_BASE_SKY * luminance(skyColor) / max(luminance(dayAmbient), 1e-3);
	ambient = mix(ambient, dayAmbient, f.x);
	return (ambient * 0.95 * (1.0 - 0.35 * shade) + cloudLight * SOFT_CLOUD_SUN * 0.9 * (0.1 + shade)) * lightHue(base);
}

// The sky the clouds fade into and their glow towards the sun, painted like BountifulStars' (deep blue
// overhead, bright horizon, sunset band, its night sky, glow around the light) from the mod's sky and
// light colours, in the same units as softCloudShade; the visible sky stays the mod's.
vec3 softCloudSky(vec3 dir, vec3 lightDir, vec3 cloudLight, float shadowTime) {
	vec3 atmSky = atmSkyColor();
	float vu = dir.y;
	float vs = max(dot(dir, lightDir), 0.0);
	float vs2 = vs * vs;
	float vs4 = vs2 * vs2;
	vec3 f = dayFactors();
	float day = f.x;
	float dusk = (1.0 - f.z) * (1.0 - f.z);
	vec3 noonUp = pow(atmSky, vec3(1.45)) * vec3(0.85, 0.92, 0.81);
	vec3 noonMiddle = pow(atmSky, vec3(0.75)) * 1.3 + noonUp * 0.65;
	vec3 dayUp = mix(noonUp, atmSky * vec3(0.72, 0.52, 0.47), dusk);
	vec3 dayMiddle = mix(noonMiddle, atmSky * vec3(1.8, 1.3, 1.2), dusk);
	vec3 nightUp = pow(SOFT_CLOUD_NIGHT_SKY * clamp(atmosphereIntensity(), 0.2, 0.9) + atmSky, vec3(0.9)) * 0.45;
	vec3 nightMiddle = sqrt(nightUp) * 0.65;
	vec3 up = mix(nightUp, dayUp, day);
	vec3 middle = mix(nightMiddle, dayMiddle * (1.0 + 0.3 * vs4), day);
	vec3 sky = mix(up, middle, pow(1.0 - max(vu, 0.0), 2.0 - 0.8 * vs4));
	float band = (1.0 - abs(vu)) * (1.0 - abs(vu));
	band = band * band * (3.0 - 2.0 * band);
	band *= (0.7 + 0.3 * vs2) * dusk * dusk * day;
	sky = mix(sky, lightHue(cloudLight) * 1.45 * (1.0 + 0.3 * vs2), band);
	float ground = smoothstep(0.0, 1.0, clamp((0.08 - vu) / 0.35, 0.0, 1.0));
	sky = mix(sky, atmSky * 0.9 + up * 0.25, ground);
	float glare = 0.075 / (1.0 - 0.925 * pow(vs, 2.55)) - 0.075;
	return sky + cloudLight * (glare * shadowTime);
}

// Soft cloud colour and alpha along dir; sceneDist is the distance to the geometry the pixel shows, 1e9 for sky.
vec4 softClouds(vec3 dir, float sceneDist, out float frontDist) {
	frontDist = 0.0;
	if(!cloudMapActive() || isEyeInWater != 0) return vec4(0.0);

	ivec2 size = textureSize(hbmCloudShape, 0);
	vec3 lightDir = hbmSunDirection();
	// Light and sky light in BountifulStars' display-like units; shadowTime fades the light's direction effects at sunrise and sunset, 1 at day and night.
	vec3 cloudLight = toDisplay(celestialLightWith(NIGHT_CLOUD_LIGHT, 1.0));
	// By day the clouds take a white light; it warms only towards sunset and keeps its own colour at night.
	vec3 f = dayFactors();
	float dusk = (1.0 - f.z) * (1.0 - f.z);
	cloudLight = mix(vec3(luminance(cloudLight)), cloudLight, mix(1.0, dusk, f.x));
	vec3 skyLight = toDisplay(ambientLight());
	float sunVisibility = clamp((hbmSunDirection().y + 0.0625) / 0.125, 0.0, 1.0);
	float shadowTime = pow(abs(sunVisibility - 0.5) * 2.0, 4.0);
	vec3 base = hbmCloudColor();
	// The mod draws its upper layers fainter and the lowest one opaque.
	float topOpacity = 0.0;
	for(int k = 0; k < 3; k++) {
		float opacity = hbmCloudLayer(k).w;
		if(opacity > topOpacity) topOpacity = opacity;
	}
	// How far the cloud layers are drawn.
	float cloudFar = SOFT_CLOUD_FAR;
#ifdef DISTANT_HORIZONS
	cloudFar = max(cloudFar, float(dhRenderDistance));
#endif
	float horizontalShare = length(dir.xz);

	// Geometry is not hidden behind the clouds: terrain takes about half the cloud's alpha so blocks
	// show through, and only geometry deep in the border fog counts as sky. Sky pixels stay at 1.
	float skyFade = 1.0;
	if(sceneDist < 1e9) {
#ifdef DISTANT_HORIZONS
		float border = pow(sceneDist / float(dhRenderDistance), 4.0);
#else
		float border = pow(sceneDist / far, 16.0);
#endif
		skyFade = 1.0 - exp(-3.0 * border);
	}
	float rainSquared = rainStrength * rainStrength;

	float T = 1.0;
	vec3 sum = vec3(0.0);
	float distanceSum = 0.0;
	float weight = 0.0;

	for(int k = 0; k < 3; k++) {
		int i = dir.y >= 0.0 ? k : 2 - k;
		vec4 layer = hbmCloudLayer(i);
		if(layer.w <= 0.0) continue;

		float centre = softCloudCentre(i);
		float cell = softCloudCell(centre);
		vec2 period = vec2(size) * cell;
		float halfHeight = SOFT_CLOUD_HEIGHT * cell * 0.5;
		float top = centre + halfHeight;
		float bottom = centre - halfHeight;
		float t0;
		float t1;
		if(abs(dir.y) < 1e-4) {
			if(cameraPosition.y < bottom || cameraPosition.y > top) continue;
			t0 = 0.0;
			t1 = 1e9;
		} else {
			float ta = (bottom - cameraPosition.y) / dir.y;
			float tb = (top - cameraPosition.y) / dir.y;
			t0 = min(ta, tb);
			t1 = max(ta, tb);
		}
		t0 = max(t0, 0.0);
		// The reference marches with a step taken from the ray's span through the slab and starts one
		// step from the camera, so a camera inside a cloud does not make the cloud a full-alpha hit at
		// distance 0. We have no TAA for its dither, so we only keep the clear zone: the walk starts at
		// max(t0, step) and the layer is skipped if that is already past its end.
		float span = t1 - t0;
		float marchStep = span / max(floor(span / SOFT_CLOUD_STEP_SIZE), SOFT_CLOUD_MIN_STEPS);
		// Near geometry a hit behind the terrain does not count; only the far border fog counts as sky.
		if(skyFade < SOFT_CLOUD_BORDER_SKY) t1 = min(t1, sceneDist);
		t1 = min(t1, cloudFar / max(horizontalShare, 1e-4));
		t0 = max(t0, marchStep);
		if(t1 <= t0) continue;

		// Walk the map cells the ray crosses. The origin is reduced into one map period so the cell
		// coordinates stay small at large world coordinates; walls and the slab ends are hit exactly
		// and every pixel samples a reachable cell at the same fractions, so no dither is needed.
		vec2 origin = layer.xy * period;
		vec2 start = mod(cameraPosition.xz - origin, period);
		ivec2 cellIndex = ivec2(floor((start + dir.xz * (t0 + 1e-3)) / cell));
		ivec2 stepDir = ivec2(sign(dir.xz));
		vec2 tDelta = vec2(
			abs(dir.x) > 1e-6 ? cell / abs(dir.x) : 1e9,
			abs(dir.z) > 1e-6 ? cell / abs(dir.z) : 1e9
		);
		vec2 tMax = vec2(1e9);
		if(abs(dir.x) > 1e-6) tMax.x = ((stepDir.x > 0 ? float(cellIndex.x + 1) : float(cellIndex.x)) * cell - start.x) / dir.x;
		if(abs(dir.z) > 1e-6) tMax.y = ((stepDir.y > 0 ? float(cellIndex.y + 1) : float(cellIndex.y)) * cell - start.y) / dir.z;

		float t = t0;
		float tHit = -1.0;
		for(int n = 0; n < SOFT_CLOUD_MAX_CELLS && t < t1; n++) {
#if DEBUG_VIEW == 1
			debugWork += 1.0;
#endif
			float ta = t;
			float tb = min(min(tMax.x, tMax.y), t1);
			if(texelFetch(hbmCloudShape, ivec2(mod(vec2(cellIndex), vec2(size))), 0).b > 0.0) {
				// Cells the map marks reachable are walked: covered cells and the side neighbours their
				// rounded edges reach into. Each tests fixed points of the stretch of the ray inside it;
				// other cells are skipped without sampling.
				if(tb > ta) {
					float previous = ta;
					for(int s = 0; s < SOFT_CLOUD_CELL_SAMPLES; s++) {
						float ts = ta + float(s) * (tb - ta) / float(SOFT_CLOUD_CELL_SAMPLES - 1);
#if DEBUG_VIEW == 1
						debugWork += 1.0;
#endif
						if(softCloudShape(cameraPosition + dir * ts, layer, centre, halfHeight, cell, period, size) > 0.0) {
							if(s == 0) {
								tHit = ta;
							} else {
								// Bisect the last outside point and this one for the first crossing.
								float lo = previous;
								float hi = ts;
								for(int r = 0; r < SOFT_CLOUD_REFINE; r++) {
									float mid = 0.5 * (lo + hi);
#if DEBUG_VIEW == 1
									debugWork += 1.0;
#endif
									if(softCloudShape(cameraPosition + dir * mid, layer, centre, halfHeight, cell, period, size) > 0.0) {
										hi = mid;
									} else {
										lo = mid;
									}
								}
								tHit = hi;
							}
							break;
						}
						previous = ts;
					}
				}
			}
			if(tHit >= 0.0) break;
			t = tb;
			if(tMax.x < tMax.y) {
				tMax.x += tDelta.x;
				cellIndex.x += stepDir.x;
			} else {
				tMax.y += tDelta.y;
				cellIndex.y += stepDir.y;
			}
		}
		if(tHit < 0.0) continue;

		// The reference's dithered march, averaged by TAA, makes thin rims translucent; measure how far
		// the ray stays inside the cloud over the next step and fade the hit by that chord.
		float chord = marchStep;
		float previousT = tHit;
		float previousShape = 0.0;
		for(int s = 1; s <= SOFT_CLOUD_EDGE_SAMPLES; s++) {
			float ts = tHit + marchStep * float(s) / float(SOFT_CLOUD_EDGE_SAMPLES);
#if DEBUG_VIEW == 1
			debugWork += 1.0;
#endif
			float shape = softCloudShape(cameraPosition + dir * ts, layer, centre, halfHeight, cell, period, size);
			if(shape <= 0.0) {
				chord = previousT - tHit + (ts - previousT) * previousShape / max(previousShape - shape, 1e-6);
				break;
			}
			previousT = ts;
			previousShape = shape;
		}

		// First hit only; the air between camera and cloud is sky colour.
		vec3 pHit = cameraPosition + dir * tHit;
		float ratio = clamp((cloudFar - horizontalShare * tHit) / cloudFar, 0.0, 1.0);
		// Haze fades the cloud into the sky only towards the far end, so near clouds keep their shading.
		float haze = (1.0 - ratio) * (1.0 - ratio);
		// Near the sun the cloud takes the sky colour with its glare; away it keeps its own.
		float sunGlow = SOFT_CLOUD_SUN_SKY * pow(max(dot(dir, lightDir), 0.0), 8.0) * shadowTime;
		vec3 cloudHdr = toLinear(mix(softCloudShade(base, pHit, layer, centre, halfHeight, cell, period, size, dir, lightDir, cloudLight, skyLight, shadowTime), softCloudSky(dir, lightDir, cloudLight, shadowTime), max(haze, sunGlow)));
		vec3 cloudColor = toneMap(cloudHdr);
		float a = sqrt(min(ratio, 0.75) / 0.75) * (layer.w / topOpacity);
		a *= chord / marchStep;
		// Geometry takes about half the cloud's alpha so blocks show through; a hit behind near geometry
		// does not count, and only the far border fog counts as sky.
		float aboveClouds = clamp((cameraPosition.y - bottom) * 0.05, 0.0, 1.0);
		float skyFadeM = mix(skyFade, 1.0, 0.4 * max(aboveClouds, rainSquared));
		a *= 0.5 + 0.5 * skyFadeM;
		if(skyFade < SOFT_CLOUD_BORDER_SKY) {
			a *= clamp((sceneDist - tHit) / marchStep, 0.0, 1.0);
		} else if(tHit > sceneDist) {
			a *= pow((skyFade - SOFT_CLOUD_BORDER_SKY) / (1.0 - SOFT_CLOUD_BORDER_SKY), 2.0);
		}
		sum += T * a * cloudColor;
		distanceSum += T * a * tHit;
		weight += T * a;
		T *= 1.0 - a;
		if(T < 0.01) break;
	}

	float alpha = 1.0 - T;
	if(alpha < 0.001) return vec4(0.0);

	vec3 cloudColor = sum / weight;
	cloudColor *= CLOUD_TINT;
	frontDist = distanceSum / weight;
	float fogDensityMod = hbmFogDensity();
	if(fogDensityMod > 0.0) {
		cloudColor = mix(atmFogColor(), cloudColor, exp(-fogDensityMod * (horizontalShare * frontDist + SOFT_CLOUD_FOG_LIFT)));
	}
	return vec4(cloudColor, alpha);
}
