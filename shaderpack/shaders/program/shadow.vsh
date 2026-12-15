/*
 * Shared shadow vertex program. It warps the shadow map per vertex.
 * PLANE_DEPTH also passes the un-warped position for /program/shadow.fsh.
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
#if defined(TERRAIN) || defined(SHADOW_WATER)
#include "/lib/block_ids.glsl"
#endif
#ifdef TERRAIN_WAVING
#include "/lib/waving.glsl"
#endif
#include "/lib/shadow.glsl"

#if defined(TERRAIN) || defined(SHADOW_WATER)
in vec4 mc_Entity;
#endif
#ifdef TERRAIN
in vec4 at_midBlock;
#endif

out vec2 texcoord;
out float vertexAlpha;
#ifdef PLANE_DEPTH
out vec3 casterPos;
#endif
#ifdef SHADOW_WATER
flat out float water;
#endif

void main() {
	vec2 tc = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;

#ifdef TERRAIN
	float category = blockCategory(mc_Entity.x);
#endif
#ifdef SHADOW_WATER
	water = isBlock(blockCategory(mc_Entity.x), BLOCK_WATER) ? 1.0 : 0.0;
#endif

	vec3 playerPos = (shadowModelViewInverse * (gl_ModelViewMatrix * gl_Vertex)).xyz;
#ifdef TERRAIN_WAVING
	if(!hbmProfileOff(HBM_PROFILE_WAVING)) playerPos += waveOffset(category, cameraPosition + playerPos, at_midBlock.xyz, (gl_TextureMatrix[1] * gl_MultiTexCoord1).y, gl_Normal);
#endif
#ifdef TERRAIN
	if(category > BLOCK_PLANT - 0.5 && category < BLOCK_PLANT_RIGID + 0.5) playerPos += plantShadowLean(gl_Normal, plantHeight(at_midBlock.y, isBlock(category, BLOCK_PLANT_UPPER)));
#endif
	vec3 shadowPos = shadowSpace(playerPos, shadowBasis(hbmShadowLightDirection()));

	texcoord = tc;
	vertexAlpha = gl_Color.a;
#ifdef PLANE_DEPTH
	// Un-warped; /program/shadow.fsh finds the triangle plane from its derivatives.
	casterPos = shadowPos;
#endif
	gl_Position = vec4(shadowDistort(shadowPos.xy), shadowPos.z, 1.0);
}
