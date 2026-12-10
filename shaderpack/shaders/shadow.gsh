#version 150

/*
 * Subdivides shadow casters for entities and block entities. The shadow map is warped per vertex
 * (shadowDistort) but looked up per fragment, so straight rasterizer edges on the big model faces
 * would miss the warp and the face would shadow itself. Terrain is 1 block and runs the GS-free
 * shadow_solid/shadow_cutout programs instead.
 */

#include "/lib/settings.glsl"
#include "/lib/shadow.glsl"

#define SHADOW_SUBDIVIDE_STEP 2.5 // longest edge, in blocks, covered by one subdivision step

layout(triangles) in;
layout(triangle_strip, max_vertices = 120) out;

in vec2 vsTexcoord[];
in float vsAlpha[];

out vec2 texcoord;
out float vertexAlpha;

void emitPoint(int i, int k, int n) {
	float fn = float(n);
	// Barycentrics (1 - i/n, (i - k)/n, k/n) on the three input vertices.
	vec3 w = vec3(1.0 - float(i) / fn, (float(i) - float(k)) / fn, float(k) / fn);

	vec3 p = w.x * gl_in[0].gl_Position.xyz + w.y * gl_in[1].gl_Position.xyz + w.z * gl_in[2].gl_Position.xyz;
	texcoord = w.x * vsTexcoord[0] + w.y * vsTexcoord[1] + w.z * vsTexcoord[2];
	vertexAlpha = w.x * vsAlpha[0] + w.y * vsAlpha[1] + w.z * vsAlpha[2];
	gl_Position = vec4(shadowDistort(p.xy), p.z, 1.0);
	EmitVertex();
}

void main() {
	vec2 p0 = gl_in[0].gl_Position.xy;
	vec2 p1 = gl_in[1].gl_Position.xy;
	vec2 p2 = gl_in[2].gl_Position.xy;
	float longest = max(length(p1 - p0), max(length(p2 - p1), length(p0 - p2))) * shadowDistance;
	int n = int(clamp(ceil(longest / SHADOW_SUBDIVIDE_STEP), 1.0, 10.0)); // 10 rows give n*n + 2n = 120 vertices; max_vertices stays a literal in GLSL 150

	// Rows from vertex 0 to the edge 1-2; each strip takes the row above and the row below.
	for(int i = 0; i < n; i++) {
		for(int k = 0; k <= i; k++) {
			emitPoint(i, k, n); // Tk
			emitPoint(i + 1, k, n); // Bk
		}
		emitPoint(i + 1, i + 1, n); // B(i+1)
		EndPrimitive();
	}
}
