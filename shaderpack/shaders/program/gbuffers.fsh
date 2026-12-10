/*
 * Vanilla-look passthrough.
 */

#include "/lib/settings.glsl"
#include "/lib/hbm_params.glsl"
#include "/lib/fog.glsl"

in vec4 vertexColor;
in vec3 viewPos;

#ifdef TEXTURED
uniform sampler2D gtexture;
in vec2 texcoord;
#endif

#ifdef LIGHTMAP
uniform sampler2D lightmap;
in vec2 lmcoord;
#endif

void main() {
	vec4 color = vertexColor;

#ifdef TEXTURED
	color *= texture(gtexture, texcoord);
#endif

#ifdef LIGHTMAP
	color *= texture(lightmap, lmcoord);
#endif

	color.rgb = applyFog(color.rgb, length(viewPos));
	gl_FragData[0] = color;
}
