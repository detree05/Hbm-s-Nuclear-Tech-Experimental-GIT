/*
 * Shared shadow fragment program: discards transparent cut-out fragments and writes opaque white.
 *   SHADOW_WATER shadow_water: only water survives, the other translucent blocks drop out.
 */

uniform sampler2D gtexture;

in vec2 texcoord;
in float vertexAlpha;
#ifdef SHADOW_WATER
flat in float water;
#endif

void main() {
#ifdef SHADOW_WATER
	// Stained glass, ice, gases and the other liquids cast no shadow.
	if(water < 0.5) discard;
#endif
	// Cut-out textures cast shadows only where opaque.
	if(texture(gtexture, texcoord).a * vertexAlpha < 0.1) discard;
	gl_FragData[0] = vec4(1.0);
}
