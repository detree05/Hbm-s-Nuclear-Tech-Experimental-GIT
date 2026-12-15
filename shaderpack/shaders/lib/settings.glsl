// Pack options.

//#define DEBUG_PARAMS // Draws the NTM parameter texels in the top right corner
//#define DEBUG_PROFILE // Lets the NTM /ntmshaderprofile command switch effects off one by one to measure their cost
#define DEBUG_VIEW 0 // Shows how much work one effect does per pixel as a heat map instead of the image [0 1 2 3 4 5 6]
#define WAVING // Plants and leaves sway in the wind
#define SOFT_CLOUDS // Clouds are soft rounded volumes instead of blocks
#define CLOUD_QUALITY 2 // Soft cloud detail: cells walked, samples per cell and refine steps [0 1 2]
#define CLOUD_HEIGHT 192 // Height of the soft clouds' lowest layer in blocks [128 144 160 176 192 208 224 240 256 288 320 352 384]
#define HANDHELD_LIGHT // A light source in your hand lights up your surroundings
#define NETHER_SMOKE // Red haze fills the Nether
#define END_BEAMS // Glowing purple beams fill the End's sky
#define WATER_CAUSTICS // Waves focus sunlight into moving patterns under water
#define WATER_REFLECTIONS 2 // Water reflections: 0 sky colours, 1 plus the sky as drawn, 2 plus terrain [0 1 2]
#define BLOOM_STRENGTH 0.10 // Soft glow around bright parts of the image [0.00 0.05 0.10 0.15 0.20 0.30]
//#define AUTO_EXPOSURE // The image adapts to bright and dark scenes, like eyes
#define SHADOWS // Draw the shadow map and read it in the lit programs
#define SCREEN_SHADOWS // Distant Horizons terrain casts shadows traced across the screen
#define SCREEN_SHADOW_STEPS 16 // Distant shadow ray steps per pixel, more catches thinner ridges and costs FPS [8 16 24 32]
#define LOD_NOISE_STRENGTH 100 // LOD texture brightness noise in percent, 0 turns it off [0 50 100 150 200]
#define LOD_EDGE_FOG 4.0 // How far LODs fade into fog at the LOD edge, 0 leaves a sharp edge [0.0 2.0 4.0 8.0]

const int shadowMapResolution = 2048; // Shadow map size in texels [1024 2048 3072 4096]
const float shadowDistance = 128.0; // Shadow range in blocks [64.0 96.0 128.0 160.0 192.0 256.0]
#define SHADOW_SAMPLES 12 // Shadow filter samples per pixel, more is smoother and slower [4 8 12 16 24]
#define SHADOW_SOFTNESS 1.0 // Shadow edge blur, kept harder in thin air and space [0.0 0.5 1.0 1.5 2.0]
#define PIXELATED_SHADOWS // Sun and moon shadows snap to the pixels of the texture they fall on
#define SHADOW_PIXEL_SIZE 1.0 // Pixelated shadow pixel size in texture pixels [0.25 0.5 1.0 2.0 4.0 8.0 16.0]
#define SHADOW_LIGHT 80 // Light in shadows in percent: below 100 less sky light in full shade, above 100 sunlight scattered into it [50 60 70 80 90 100 150 200 250 300]

#if DEBUG_VIEW > 0
float debugWork = 0.0; // work counted for the DEBUG_VIEW heat map, written by the program that does it
#endif

// Uniforms that several libs need, declared once here because every program includes this file first.
uniform vec3 cameraPosition;
uniform float rainStrength;
uniform float frameTimeCounter;
uniform float far; // render distance in blocks
uniform int dhRenderDistance; // Distant Horizons render distance in blocks, 0 without it
// Angelica's shadow camera, frozen with its terrain snapshot.
uniform mat4 shadowModelViewInverse;
