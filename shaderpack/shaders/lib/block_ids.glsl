// Block ids from block.properties (mc_Entity.x), written by the mod's /ntmshaderids generator (com.hbm.commands.CommandShaderIds). Keep both in step.
// 10001-10004 must stay contiguous: lit.vsh tests that range for the flat diffuse factor.
// Glowing blocks get id + 100 (10101-10109) or 10100: idGlows() spots them, blockCategory() maps them back to their category.

const float BLOCK_PLANT = 10001.0; // one-block plants and the lower half of two-block plants: flat diffuse, sway at the top
const float BLOCK_PLANT_UPPER = 10002.0; // upper half of two-block plants: flat diffuse, sway from the bottom on
const float BLOCK_PLANT_RIGID = 10003.0; // crossed blocks that keep still (cobweb, mushrooms, sugar cane, kelp): flat diffuse
const float BLOCK_HANGING = 10004.0; // hanging vines (columns from the ceiling): flat diffuse, the whole column sways very little
const float BLOCK_FOLIAGE = 10005.0; // leaves: normal light, the whole block sways a little
const float BLOCK_WALL_VINE = 10006.0; // wall vines: normal light, sway along their wall only
const float BLOCK_WATER = 10007.0; // water: own colour, reflections and a slight bob; the only translucent block in the shadow map
const float BLOCK_LIQUID = 10008.0; // other liquids: slow waves and a sheen, their own colour kept
const float BLOCK_GLASS = 10009.0; // glass and ice: a sheen of the sky and the star
const float BLOCK_GLOW = 10100.0; // light sources: bright texels glow, as strong as the block light at the face; 10101-10109 are 10001-10009 that also glow

bool isBlock(float entity, float id) {
	return abs(entity - id) < 0.5;
}

bool idGlows(float id) {
	return id > BLOCK_GLOW - 0.5 && id < BLOCK_GLOW + 9.5;
}

// The category of a block id, with the glow of a glowing variant removed; 10100 has none.
float blockCategory(float id) {
	return idGlows(id) ? id - 100.0 : id;
}

// Blocks from the plant's root to this vertex; the upper half of a two-block plant adds one.
float plantHeight(float midBlockY, bool upper) {
	return clamp(0.5 - midBlockY / 64.0, 0.0, 1.0) + (upper ? 1.0 : 0.0);
}
