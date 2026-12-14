/*
 * Coloured lamp light volume the mod hands to the pack: the level and colour of the brightest
 * coloured lamp light around the camera, sampled per fragment. Needs /lib/settings.glsl,
 * /lib/hbm_params.glsl and /lib/light.glsl first.
 */

uniform sampler2D hbmLights;

// Lamp colour by colour code: 1 white, 2 green, 3 blue, 0 none.
vec3 lampColour(int colour) {
	if(colour == 1) return LAMP_WHITE_COLOR;
	if(colour == 2) return LAMP_GREEN_COLOR;
	if(colour == 3) return LAMP_BLUE_COLOR;
	return vec3(0.0);
}

// One cell of the window: rgb the lamp colour premultiplied by its share of the block light, a
// that share; level gets the cell's lamp level (0 outside the window). Cell byte layout in the
// ShaderPackLights Javadoc (bits 0-3 level, 4-5 colour, 6-7 excess).
vec4 lampCell(ivec3 p, ivec3 origin, out float level) {
	level = 0.0;
	if(any(lessThan(p, origin)) || any(greaterThanEqual(p, origin + 128))) return vec4(0.0);
	ivec3 w = p & 127;
	ivec2 texel = ivec2((w.x >> 2) + 32 * (w.y & 15), w.z + 128 * (w.y >> 4));
	int cell = int(round(texelFetch(hbmLights, texel, 0)[w.x & 3] * 255.0));
	int d = cell >> 6;
	int colour = (cell >> 4) & 3;
	level = float(cell & 15);
	float share = clamp((2.5 - float(d)) / 2.0, 0.0, 1.0);
	return vec4(lampColour(colour) * share, share);
}

// Coloured lamp light at a face: rgb the weighted lamp colour, a its share of the block light.
// worldLevel is the lightmap block level without the handheld light. The volume's own per-cell
// shares decide the volume part; the lamp in the player's hand takes over as its level rises
// above worldLevel.
vec4 lampLight(vec3 worldPos, vec3 normal, float worldLevel, float heldLevel) {
	if(worldLevel <= 0.0 && heldLevel <= 0.0) return vec4(0.0);
	vec4 Pv = vec4(0.0);
	if(hbmLampsOk()) {
		vec3 s = worldPos + normal * 0.5 - 0.5;
		ivec3 base = ivec3(floor(s));
		vec3 f = fract(s);
		ivec3 origin = hbmLampOrigin();
		vec4 sum = vec4(0.0);
		float total = 0.0;
		for(int i = 0; i < 8; i++) {
			ivec3 offset = ivec3(i & 1, (i >> 1) & 1, (i >> 2) & 1);
			vec3 weight = mix(1.0 - f, f, vec3(offset));
			float w = weight.x * weight.y * weight.z;
			float cellLevel;
			vec4 cell = lampCell(base + offset, origin, cellLevel);
			if(cellLevel > 0.0) {
				total += w;
				sum += cell * w;
			}
		}
		if(total > 0.0) Pv = sum / total;
	}
	float h = 0.0;
	vec4 Ph = vec4(0.0);
	if(heldLevel > 0.0) {
		h = clamp((heldLevel - worldLevel + 1.0) / 2.0, 0.0, 1.0);
		int heldColour = hbmHeldLampColour();
		Ph = heldColour != 0 ? vec4(lampColour(heldColour), 1.0) : vec4(0.0);
	}
	vec4 P = mix(Pv, Ph, h);
	return P.a > 0.001 ? vec4(P.rgb / P.a, P.a) : vec4(0.0);
}
