/*
 * Nether and End effects after BountifulStars 0.0.3, reimplemented.
 * Needs /lib/settings.glsl, /lib/hbm_params.glsl, /lib/fog.glsl and /lib/light.glsl first.
 */

uniform sampler2D noisetex; // textures/noise.png: R white noise (Nether smoke), B blue noise (End beams)

const float END_BEAM_CENTER = 68.0; // height of the middle of the End's beam band, blocks
const float END_BEAM_BAND = 200.0; // the End's stars fade towards the horizon while the camera is within this many blocks of the beam band
const float NETHER_SMOKE_BOTTOM = 28.0; // height where the smoke is thickest, blocks
const float NETHER_SMOKE_HEIGHT = 200.0; // it thins out over this many blocks above, ten times faster below
const float NETHER_SMOKE_DENSITY = 0.4; // BountifulStars' opacity per 8 blocks of coverage
const float NETHER_SMOKE_STEP = 2.0; // spacing of the world planes the samples sit between, blocks: BountifulStars' TAA averages its 8-block samples, ours must be dense enough alone
const float NETHER_SMOKE_FINE = 0.0223; // mean (noise^2)^4 of the linearly filtered white noise, what the fine octaves average to
const int NETHER_SMOKE_MAX_STEPS = int(NETHER_FOG_RANGE / NETHER_SMOKE_STEP) + 2; // upper bound of a netherSmoke march, the longer of the two dimension marches
const vec3 END_ORANGE = vec3(1.0, 0.3, 0.0); // colour of the beams' veins
const float END_BEAM_RANGE = 1536.0; // furthest beam light, blocks
const int END_BEAM_NEAR_STEPS = 30; // steps through the shadow map
const int END_BEAM_FAR_STEPS = 40; // steps beyond it

float endStarHash(vec2 p) {
	return fract(sin(dot(p, vec2(12.9898, 4.1414))) * 43758.54953);
}

// Stars on a 1/1024 grid projected onto a cube, faint towards the horizon, more so while the camera is near the beam band.
vec3 endStars(vec3 dir) {
	vec3 c = 0.65 * dir / (abs(dir.y) + length(dir.xz));
	vec2 cell = c.xz * 0.5;
	if(dir.y < 0.0) cell += 100.0;
	cell = floor(cell * 1024.0) / 1024.0;
	float star = endStarHash(cell) * endStarHash(cell + 0.1) * endStarHash(cell + 0.23);
	star = max(star - 0.7, 0.0);
	star *= star;
	vec3 stars = star * END_SKY_COLOR * 3000.0;
	float up = abs(dir.y);
	float low = (1.0 - up) * (1.0 - up);
	stars *= min(low + 0.015, 0.05) + 0.015;
	float band = max(END_BEAM_BAND - abs(END_BEAM_CENTER - cameraPosition.y), 0.0) / END_BEAM_BAND;
	stars *= pow(smoothstep(0.0, 0.25, up), min(band + 0.001, 1.0));
	return stars;
}

// Beam colour at a camera-relative position, a purple band with faint orange veins. Measured on BountifulStars'
// screen the beams are purple (0.47 : 0.17 : 1), i.e. its dragon factor is 0 in 1.7.10's End, so no orange boost
// near the main island.
vec3 endBeamColor(vec3 playerPos, float scale) {
	float horizontal = length(playerPos.xz);
	vec3 purple = normalize(END_LIGHT_COLOR * END_LIGHT_COLOR * END_LIGHT_COLOR) * 2.5;
	vec3 orange = END_ORANGE * 300.0;
	vec2 plane = (playerPos.xz + cameraPosition.xz) * 0.0007 * scale;
	vec2 wind = vec2(frameTimeCounter * 0.001);
	// Layered noise from broad clouds to fine fire.
	float n = (textureLod(noisetex, plane * 0.175 - wind, 0.0).b * 0.5 + textureLod(noisetex, plane * 0.04375 + wind * 0.5, 0.0).b * 2.0 + textureLod(noisetex, plane * 0.7 - wind, 0.0).b * 0.5) / 3.0;
	float fire = textureLod(noisetex, abs(plane * 0.1) - wind, 0.0).b;
	float spread = (2000.0 * n * n + 40.0 * fire) * 0.001 * (250.0 + 0.5 * horizontal);
	float off = abs(playerPos.y + cameraPosition.y - END_BEAM_CENTER);
	// 1.0 - smoothstep(0.0, w, x) stands for BountifulStars' reversed smoothstep, which GLSL leaves undefined.
	float band = 0.5 * (1.0 - smoothstep(0.0, spread, off)) + 0.5 * (1.0 - smoothstep(0.0, 4.0 * spread, off));
	float glow = n * n * 0.7 + 0.3 * fire;
	band *= band;
	band *= band;
	glow = pow(glow * band, 1.75);
	float vein = fire - 0.5;
	vein *= vein;
	vein *= vein;
	vec3 color = purple + orange * (0.0015 + 0.2 * smoothstep(0.0, 256.0, horizontal) * vein);
	return glow * color * (1.0 + smoothstep(0.0, 128.0, horizontal));
}

// Linear light the End's beams add along a view ray, dir = world view direction.
vec3 endBeams(vec3 dir, float sceneDist, bool sky) {
	float maxDistance = END_BEAM_RANGE;
	float scale = 1.0;
#ifdef DISTANT_HORIZONS
	maxDistance = max(END_BEAM_RANGE, float(dhRenderDistance) * 0.5);
	scale = END_BEAM_RANGE / maxDistance;
#endif
	float rayEnd = sky ? maxDistance : min(sceneDist, maxDistance);
#ifndef DISTANT_HORIZONS
	// Geometry fading into the border fog lets the beams behind it through.
	if(!sky) rayEnd = mix(rayEnd, maxDistance, endFogShare(sceneDist));
#endif
	float nearEnd = min(min(far, shadowDistance) * 0.98, maxDistance);
	vec3 result = vec3(0.0);
	float last = 0.0;
	int total = rayEnd <= nearEnd ? END_BEAM_NEAR_STEPS : END_BEAM_NEAR_STEPS + END_BEAM_FAR_STEPS;
#ifdef END_BEAMS_SHADOWED
	mat3 basis = shadowBasis(hbmShadowLightDirection());
#endif
	for(int i = 1; i <= total; i++) {
#if DEBUG_VIEW == 5
		debugWork += 1.0;
#endif
		float next;
		float density = 1.0;
		if(i <= END_BEAM_NEAR_STEPS) {
			next = pow((float(i) - 0.5) / float(END_BEAM_NEAR_STEPS), 1.3) * nearEnd;
		} else {
			next = mix(nearEnd, maxDistance, pow((float(i - END_BEAM_NEAR_STEPS) - 0.5) / float(END_BEAM_FAR_STEPS), 2.5));
		}
		// A fixed mid-step position instead of BountifulStars' dither (we have no TAA), and the last slice ends exactly
		// at the surface so terrain shows no bands.
		bool lastStep = next >= rayEnd || i == total;
		if(lastStep) next = rayEnd;
		vec3 pos = dir * next;
#ifdef END_BEAMS_SHADOWED
		// Near steps read the shadow map so islands cast shafts into the beams.
		if(i <= END_BEAM_NEAR_STEPS) {
			vec3 s = shadowSpace(pos, basis);
			vec2 uv = shadowDistort(s.xy);
			if(length(uv) < 1.0) {
				float occluder = texelFetch(shadowtex0, ivec2((uv * 0.5 + 0.5) * float(shadowMapResolution)), 0).r;
				density = clamp((occluder - (s.z * 0.5 + 0.5)) * 65536.0, 0.0, 1.0);
			}
		}
#endif
		// Slices are weighted by BountifulStars' fog curve so the density does not depend on where the steps fall.
		float w0 = smoothstep(0.0, 1.0, pow(last / maxDistance, 0.55));
		float w1 = smoothstep(0.0, 1.0, pow(next / maxDistance, 0.55));
		result += density * (w1 - w0) * endBeamColor(pos, scale);
		last = next;
		if(lastStep) break;
	}
	return result;
}

// Smooth 3D value noise from the white-noise channel, 128 offset slices along z.
float smokeNoise3(vec3 p) {
	p.z = fract(p.z) * 128.0;
	float iz = floor(p.z);
	float fz = p.z - iz;
	vec2 a = vec2(23.0, 29.0) * iz / 128.0;
	vec2 b = vec2(23.0, 29.0) * (iz + 1.0) / 128.0;
	return mix(textureLod(noisetex, p.xy + a, 0.0).r, textureLod(noisetex, p.xy + b, 0.0).r, fz);
}

// Smoke along a view ray up to dist blocks, rgb in BountifulStars' display-like units, a its coverage. Its TAA keeps the two coarse octaves of its noise (tall wisps) and averages the two fine ones, which fixed 8-block steps showed as fibres, so the fine ones are added at their mean and the coarse ones sampled on world planes.
vec4 netherSmoke(vec3 dir, float dist) {
	float range = netherFogRange();
	float end = min(dist, range);
	// Samples sit midway between world planes NETHER_SMOKE_STEP apart across the ray's dominant axis, each weighted by the length of ray between them, so they stay put in the world while the camera moves; samples at fixed distances from the camera slid through the noise and made the wisps twitch in flight.
	vec3 ad = abs(dir);
	int axis = ad.x >= ad.y && ad.x >= ad.z ? 0 : (ad.y >= ad.z ? 1 : 2);
	float da = dir[axis];
	float ca = cameraPosition[axis];
	float gap = NETHER_SMOKE_STEP / abs(da);
	float t1 = ((floor(ca / NETHER_SMOKE_STEP) + step(0.0, da)) * NETHER_SMOKE_STEP - ca) / da;
	int count = int(end / gap) + 2;
	float coverage = 0.0;
	for(int i = 0; i < count; i++) {
		float t0 = max(t1 - gap, 0.0);
		if(t0 >= end) break;
#if DEBUG_VIEW == 5
		debugWork += 1.0;
#endif
		float len = min(t1, end) - t0;
		float t = 0.5 * (t0 + t1);
		vec3 pos = cameraPosition + dir * t;
		float height = abs(pos.y - NETHER_SMOKE_BOTTOM);
		if(pos.y < NETHER_SMOKE_BOTTOM) height *= 10.0;
		float altitude = 1.0 - min(height / NETHER_SMOKE_HEIGHT, 1.0);
		float fadeOut = 1.0 - max(1.0 - t / range, 0.0);
		fadeOut = 1.0 - fadeOut * fadeOut;
		vec3 wind = vec3(frameTimeCounter * 0.002);
		vec3 q = pos * 0.001;
		q.y += q.x;
		q += smokeNoise3(q - wind) * 0.01;
		q *= vec3(2.0, 0.5, 2.0);
		float a2 = altitude * altitude;
		// The two fine octaves at their mean, which is what BountifulStars' TAA leaves of them.
		float sum = 2.0 * NETHER_SMOKE_FINE * a2 * a2;
		// The two coarse octaves sampled.
		for(int o = 0; o < 2; o++) {
			float s = smokeNoise3(q + wind);
			s *= s;
			s *= altitude;
			s *= s;
			s *= s;
			sum += s;
			q *= 2.0;
			wind *= -2.0;
		}
		coverage += sum * fadeOut * len;
		t1 += gap;
	}
	return vec4(netherColor() * 3.0, min(coverage * NETHER_SMOKE_DENSITY / 8.0, 1.0));
}

// BountifulStars' Nether bloom fog: its bloom input grows up to 15x (1 + 14 at its default) and its bloom weight from 0.7x to 1.8x its 0.12 with distance, so the distance glows; the factors 140 and 1.2 are its 14 and 0.12 over our bloom slider's default 0.10, so at the default it is BountifulStars' and with bloom off it is off.
float netherBloomBoost(float dist) {
	float x = dist / max(netherFogRange(), 96.0);
	x = x * x * x;
	return 1.0 + 140.0 * BLOOM_STRENGTH * (1.0 - exp(-8.0 * x));
}

float netherBloomWeight(float dist) {
	float x = dist / max(netherFogRange(), 96.0);
	x *= x;
	x *= x;
	return 1.2 * BLOOM_STRENGTH * mix(0.7, 1.8, 1.0 - exp(-8.0 * x));
}
