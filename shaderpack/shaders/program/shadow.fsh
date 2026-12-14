/*
 * Shared shadow fragment program: discards transparent cut-out fragments and writes opaque white.
 * PLANE_DEPTH writes the triangle plane's depth at the un-warped position instead of interpolating
 * the warped vertices.
 *   SHADOW_WATER shadow_water: only water survives, the other translucent blocks drop out.
 */

#ifdef PLANE_DEPTH
#include "/lib/settings.glsl"
#include "/lib/shadow.glsl"
#endif

uniform sampler2D gtexture;

in vec2 texcoord;
in float vertexAlpha;
#ifdef PLANE_DEPTH
in vec3 casterPos;
#endif
#ifdef SHADOW_WATER
flat in float water;
#endif

void main() {
#ifdef PLANE_DEPTH
	// Derivatives before any discard, where they are still defined.
	vec3 n = cross(dFdx(casterPos), dFdy(casterPos));
#endif
#ifdef SHADOW_WATER
	// Stained glass, ice, gases and the other liquids cast no shadow.
	if(water < 0.5) discard;
#endif
	// Cut-out textures cast shadows only where opaque.
	if(texture(gtexture, texcoord).a * vertexAlpha < 0.1) discard;
#ifdef PLANE_DEPTH
	vec2 u = shadowUndistort(gl_FragCoord.xy / float(shadowMapResolution) * 2.0 - 1.0, SHADOW_DISTORTION);
	float z = casterPos.z;
	if(abs(n.z) > 0.1 * length(n))
		z -= (n.x * (u.x - casterPos.x) + n.y * (u.y - casterPos.y)) / n.z;
	gl_FragDepth = clamp(z * 0.5 + 0.5, 0.0, 1.0);
#endif
	gl_FragData[0] = vec4(1.0);
}
