/*
 * Vanilla-look passthrough.
 */

#include "/lib/settings.glsl"
// The target list sits after the settings include: DEBUG_VIEW and the program's defines only exist from here on.
#if DEBUG_VIEW == 6
/* RENDERTARGETS: 0,3 */
#else
/* RENDERTARGETS: 0 */
#endif
#include "/lib/hbm_params.glsl"
#include "/lib/color_mults.glsl"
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
#if DEBUG_VIEW == 6
	gl_FragData[1] = vec4(1.0 / 8.0, 0.0, 0.0, 1.0);
#endif
}
