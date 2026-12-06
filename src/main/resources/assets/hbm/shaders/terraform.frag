#version 120

uniform sampler2D mask;
uniform float progress;
uniform float water;

// Mask RGB is the colour the pixel takes, alpha 0 never changes, 1..254 greening
// threshold, 255 crater water.
void main() {
	vec4 m = texture2D(mask, gl_TexCoord[0].xy);
	float a = floor(m.a * 255.0 + 0.5);

	bool greened = a >= 1.0 && progress * 254.0 >= a;
	bool flooded = a == 255.0 && water >= 1.0;
	if (!greened && !flooded) {
		discard;
	}

	gl_FragColor = vec4(m.rgb * gl_Color.rgb, gl_Color.a);
}
