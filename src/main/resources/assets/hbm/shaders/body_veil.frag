#version 120

uniform sampler2D bodyTex;

void main() {
	float alphaMask = texture2D(bodyTex, gl_TexCoord[0].xy).a;
	gl_FragColor = vec4(gl_Color.rgb, alphaMask * gl_Color.a);
}
