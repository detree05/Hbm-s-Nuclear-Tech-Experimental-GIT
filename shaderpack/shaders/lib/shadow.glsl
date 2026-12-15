/*
 * Shadow map geometry shared by the shadow pass and every lit program.
 * Needs /lib/settings.glsl first.
 *
 * Angelica's shadow camera ignores axial tilt and the orbit sky, so program/shadow.vsh undoes
 * Angelica's shadow view with shadowModelViewInverse, and every program places positions with
 * shadowSpace + shadowDistort along hbmShadowLightDirection().
 *
 * The shadow program writes the triangle plane's depth per fragment, see /program/shadow.fsh.
 */

const float shadowDistanceRenderMul = 1.0; // cull shadow casters at shadowDistance, not at the render distance
const bool shadowHardwareFiltering0 = false; // shadowtex0 also holds water and is read as plain depth
const bool shadowHardwareFiltering1 = true; // shadowtex1, opaque casters only, is a depth-compare sampler

#define SHADOW_DEPTH_RANGE 256.0 // blocks covered along the light, each way
#define SHADOW_DISTORTION 0.85 // 0 = even texels, towards 1 = more texels near the player
#define SHADOW_SNAP 2.0 // the map origin moves on this grid, in blocks, so shadows don't swim while walking

// World-to-light rotation, rows x and y span the map, row z points at the light.
mat3 shadowBasis(vec3 light) {
	vec3 reference = abs(light.z) < 0.99 ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
	vec3 x = normalize(cross(reference, light));
	vec3 y = cross(light, x);
	return transpose(mat3(x, y, light));
}

// Camera-relative world position to undistorted shadow coordinates, xy -1..1 across the map, z clip depth (nearer the light = smaller).
vec3 shadowSpace(vec3 playerPos, mat3 basis) {
	vec3 cellOffset = cameraPosition - floor(cameraPosition / SHADOW_SNAP + 0.5) * SHADOW_SNAP;
	vec3 p = basis * (playerPos + cellOffset);
	return vec3(p.xy / shadowDistance, -p.z / SHADOW_DEPTH_RANGE);
}

float shadowDistortFactor(vec2 p, float d) {
	return length(p) * d + (1.0 - d);
}

vec2 shadowDistort(vec2 p) {
	return p / shadowDistortFactor(p, SHADOW_DISTORTION);
}

// Exact inverse of the distortion with strength d.
vec2 shadowUndistort(vec2 q, float d) {
	return q * (1.0 - d) / (1.0 - d * length(q));
}

// Size in blocks of one shadow texel around an undistorted position, along the radius (the coarser direction).
float shadowTexelSize(vec2 p) {
	float f = shadowDistortFactor(p, SHADOW_DISTORTION);
	return 2.0 * shadowDistance / float(shadowMapResolution) * f * f / (1.0 - SHADOW_DISTORTION);
}

// Upright blades are edge-on to a high sun and become sub-texel slivers that shimmer, so the map gets them leaned (both faces one way);
// plant receivers look up the map at the same leaned point.
const float PLANT_SHADOW_LEAN = 0.35; // blocks of lean per block of plant height, shadow map only

vec3 plantShadowLean(vec3 normal, float h) {
	vec2 n = normal.xz;
	if(dot(n, n) < 0.25) return vec3(0.0);
	n = normalize(n);
	// Opposite faces of a blade have opposite normals: pick one sign so both lean together (n.y is world z).
	if(n.y < -0.001 || (abs(n.y) <= 0.001 && n.x < 0.0)) n = -n;
	return vec3(n.x, 0.0, n.y) * (PLANT_SHADOW_LEAN * h);
}
