#version 120

uniform float iTime;
uniform float viewElevation;
uniform float diskAzimuth;
uniform float emission;  // how much of the disk light reaches the viewer
uniform float occlusion; // how much of the sky behind the hole and its haze may be hidden
uniform sampler2D iChannel1;

const float pi = 3.1415927;

float hash(float x){ return fract(cos(x*124.123)*412.0); }
float hash(vec2 x){ return fract(cos(dot(x.xy,vec2(2.31,53.21))*124.123)*412.0); }
float hash(vec3 x){ return fract(cos(dot(x.xyz,vec3(2.31,53.21,17.7))*124.123)*412.0); }

float sdSphere( vec3 p, float s ) {
	return length(p)-s;
}

float sdCappedCylinder( vec3 p, vec2 h ) {
	vec2 d = abs(vec2(length(p.xz),p.y)) - h;
	return min(max(d.x,d.y),0.0) + length(max(d,0.0));
}

vec2 quantize(vec2 inp, vec2 period) {
	return floor(inp / period) * period;
}

// Disk noise at radius dr and angle a. The noise texture does not tile: fade to a copy
// shifted by half a texture near its edge
float diskNoise(float dr, float a) {
	vec2 tuv = vec2(dr, (a * (0.01 + (dr - 0.25) * 0.002) + 2.0 * pi + iTime * 0.002) * 10.0);
	float edge = abs(fract(tuv.y) * 2.0 - 1.0);
	return mix(texture2D(iChannel1, tuv).r, texture2D(iChannel1, tuv + vec2(0.0, 0.5)).r, smoothstep(0.7, 1.0, edge));
}

void main() {
	// vec2 pp = quantize(gl_TexCoord[0].xy, vec2(0.03125, 0.03125));
	vec2 pp = gl_TexCoord[0].xy;
	pp = -1.0 + 2.0 * pp;
	pp *= 2.0;

	vec3 lookAt = vec3(0.0, -0.1, 0.0);

	float eyer = 2.0;

	vec3 ro = eyer * vec3(-cos(viewElevation), sin(viewElevation), 0.0);

	vec3 front = normalize(lookAt - ro);
	vec3 left = vec3(0.0, 0.0, -1.0);
	vec3 up = normalize(cross(front, left));
	vec3 rd = normalize(front * 1.5 + left * pp.x + up * pp.y);

	vec3 bh = vec3(0.0, 0.0, 0.0);
	float bhr = 0.25;
	float bhmass = 8.0;
	bhmass *= 0.001; // premul G

	vec3 p = ro;
	vec3 pv = rd;


	float dt = 0.02;
	vec3 col = vec3(0.0);
	float alpha = 1.0;
	float noncaptured = 1.0;
	vec3 glow = vec3(0.0);

	vec3 c1 = vec3(0.05, 0.2, 0.5);
	vec3 c2 = vec3(0.3, 0.6, 1.0);

	for(float t = 0.0; t < 1.0; t += 0.0035) {
		float y0 = p.y - bh.y;
		float sdh = length(p - bh) - bhr;
		float ddt = dt * clamp(sdh * 4.0, 0.25, 1.0);
		p += pv * ddt * noncaptured;

		vec3 bhv = bh - p;
		float r = dot(bhv, bhv);
		pv += normalize(bhv) * ((bhmass) / r) * (ddt / dt);

		noncaptured = smoothstep(0.0, 0.01, sdSphere(p - bh, bhr));

		float dr = length(bhv.xz);
		float h = sqrt(max(0.0, 0.99 * 0.99 - (dr - 0.8) * (dr - 0.8))) / 50.0;
		float y1 = p.y - bh.y;
		float ylo = min(y0, y1);
		float yhi = max(y0, y1);
		float diskWeight = (yhi - ylo > 1e-5) ? max(0.0, min(yhi, h) - max(ylo, -h)) / (yhi - ylo) : step(abs(y1), h);

		if(diskWeight > 0.0) {
			// Angle around the disk in its own frame, so the pattern stays put when the viewer moves
			// around it (or over its pole). Fade between two wraps to hide the atan seam
			float da = atan(bhv.x, bhv.z) + diskAzimuth;
			float daA = mod(da + pi, 2.0 * pi) - pi;
			float daB = mod(da, 2.0 * pi);
			float tex = mix(diskNoise(dr, daA), diskNoise(dr, daB), smoothstep(0.6, 0.9, abs(daA) / pi));
			vec3 dcol = mix(c2, c1, pow(length(bhv) - bhr, 2.0)) * max(0.0, tex + 0.15) * (4.0 / ((0.001 + (length(bhv) - bhr) * 50.0)));
			col += max(vec3(0.0), dcol * diskWeight * noncaptured * (ddt / dt));
		}

		//col += dcol * (1.0/dr) * noncaptured * 0.01;

		// glow
		vec3 g = vec3(0.5, 0.8, 1.0) * (3.0/vec3(dot(bhv,bhv))) * 0.0008 * noncaptured * clamp(r, 0.8, 0.9) * (ddt / dt);
		col += g;
		glow += g;
		col -= 0.0004 * (ddt / dt);

		if(r < 0.5) {
			alpha = 1.0;
		} else {
			alpha = col.b;
		}
	}

	// Rays that fell into the hole keep the disk light picked up in front of it,
	// but not the haze, so the shadow itself stays black
	col -= glow * (1.0 - noncaptured);

	// Map the accumulated brightness to the KSS2 Kerr palette: blue saturates
	// first, then green, then red, so highlights go pale ice-blue, never pure white
	vec3 mapped = vec3(1.0) - exp(-max(col.b, 0.0) * 3.0 * vec3(0.13, 0.32, 1.0));

	// The haze and the disk tips still have some coverage at the quad border: fade it out
	// towards the inscribed circle so the quad never shows as a square
	float edgeFade = 1.0 - smoothstep(0.6, 1.0, length(gl_TexCoord[0].xy * 2.0 - 1.0));
	float coverage = clamp(alpha, 0.0, 1.0) * edgeFade;

	// Premultiplied alpha (GL_ONE, GL_ONE_MINUS_SRC_ALPHA): with emission == occlusion this is
	// the plain alpha blend of mapped by coverage; the atmosphere dims the two separately
	gl_FragColor = vec4(mapped * (coverage * emission), coverage * occlusion);
}
