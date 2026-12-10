/*
 * Bloom tiles and the exposure texel shared by composite1 (writes them into colortex6) and final (reads them).
 * Needs /lib/settings.glsl first.
 */

uniform float viewWidth;
uniform float viewHeight;

const int BLOOM_FIRST_LOD = 2; // first bloom tile, 1/4 of the screen (tiles run 1/4 to 1/128)
const int BLOOM_LAST_LOD = 7; // last bloom tile, 1/128 of the screen
const float BLOOM_TILE_GAP = 0.01; // uv gap between tiles, so one tile's blur stays out of the next
const float EXPOSURE_MIN = 0.6; // lower limit of auto exposure
const float EXPOSURE_MAX = 2.5; // upper limit of auto exposure

// The tiles sit side by side along the bottom; tile lod spans origin .. origin + exp2(-lod) in uv.
vec2 bloomTileOrigin(int lod) {
	vec2 origin = vec2(0.0);
	for(int l = BLOOM_FIRST_LOD; l < BLOOM_LAST_LOD; l++) {
		if(l < lod) origin.x += exp2(-float(l)) + BLOOM_TILE_GAP;
	}
	return origin;
}

// The top right pixel, clear of the tiles.
ivec2 exposureTexel() {
	return ivec2(viewWidth, viewHeight) - 1;
}
