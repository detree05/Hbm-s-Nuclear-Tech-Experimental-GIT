out vec4 vertexColor;
out vec3 viewPos;

#ifdef TEXTURED
out vec2 texcoord;
#endif

#ifdef LIGHTMAP
out vec2 lmcoord;
#endif

void main() {
	vertexColor = gl_Color;
	viewPos = (gl_ModelViewMatrix * gl_Vertex).xyz;

#ifdef TEXTURED
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
#endif

#ifdef LIGHTMAP
	lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
#endif

	gl_Position = ftransform();
}
