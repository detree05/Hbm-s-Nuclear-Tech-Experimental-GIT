/*
 * Shared shadow vertex program. Without SUBDIVIDE it warps the shadow map per vertex;
 * with SUBDIVIDE (entities and block entities) it hands undistorted positions to /shadow.gsh,
 * which subdivides the large model triangles before warping them.
 *   TERRAIN  shadow_solid and shadow_cutout: plants sway with WAVING
 *   SHADOW_WATER shadow_water: water only, the only translucent caster
 */

#include "/lib/settings.glsl"
#include "/lib/hbm_params.glsl"
#ifdef TERRAIN
#ifdef WAVING
#define TERRAIN_WAVING
#endif
#endif
#if defined(TERRAIN_WAVING) || defined(SHADOW_WATER)
#include "/lib/block_ids.glsl"
#endif
#ifdef TERRAIN_WAVING
#include "/lib/waving.glsl"
#endif
#include "/lib/shadow.glsl"

uniform mat4 shadowModelViewInverse;

#if defined(TERRAIN_WAVING) || defined(SHADOW_WATER)
in vec4 mc_Entity;
#endif
#ifdef TERRAIN_WAVING
in vec4 at_midBlock;
#endif

#ifdef SUBDIVIDE
out vec2 vsTexcoord;
out float vsAlpha;
#else
out vec2 texcoord;
out float vertexAlpha;
#endif
#ifdef SHADOW_WATER
flat out float water;
#endif

void main() {
	vec2 tc = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;

#ifdef SHADOW_WATER
	water = isBlock(blockCategory(mc_Entity.x), BLOCK_WATER) ? 1.0 : 0.0;
#endif

	vec3 playerPos = (shadowModelViewInverse * (gl_ModelViewMatrix * gl_Vertex)).xyz;
#ifdef TERRAIN_WAVING
	if(!hbmProfileOff(HBM_PROFILE_WAVING)) playerPos += waveOffset(blockCategory(mc_Entity.x), cameraPosition + playerPos, at_midBlock.xyz, (gl_TextureMatrix[1] * gl_MultiTexCoord1).y, gl_Normal);
#endif
	vec3 shadowPos = shadowSpace(playerPos, shadowBasis(hbmShadowLightDirection()));

#ifdef SUBDIVIDE
	// Undistorted; /shadow.gsh warps each subdivided vertex.
	vsTexcoord = tc;
	vsAlpha = gl_Color.a;
	gl_Position = vec4(shadowPos, 1.0);
#else
	texcoord = tc;
	vertexAlpha = gl_Color.a;
	gl_Position = vec4(shadowDistort(shadowPos.xy), shadowPos.z, 1.0);
#endif
}
