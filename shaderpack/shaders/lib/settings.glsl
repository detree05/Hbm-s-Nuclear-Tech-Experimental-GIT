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
#define BLOOM_STRENGTH 0.10 // Soft glow around bright parts of the image [0.00 0.03 0.05 0.08 0.10 0.12 0.15 0.20 0.25 0.30 0.40 0.50]
//#define AUTO_EXPOSURE // The image adapts to bright and dark scenes, like eyes
#define SHADOWS // Draw the shadow map and read it in the lit programs
#define SCREEN_SHADOWS // Distant Horizons terrain casts shadows traced across the screen
#define SCREEN_SHADOW_STEPS 16 // Distant shadow ray steps per pixel, more catches thinner ridges and costs FPS [8 16 24 32]
#define LOD_NOISE_STRENGTH 100 // LOD texture brightness noise in percent, 0 turns it off [0 50 100 150 200]
#define LOD_EDGE_FOG 4.0 // How far LODs fade into fog at the LOD edge, 0 leaves a sharp edge [0.0 2.0 4.0 8.0]

// Lighting.
#define LIGHT_TEMPERATURE 5000 // Colour temperature of the sun's and the sky's light by day in kelvin, 6500 is neutral (the light before this option), lower is warmer [3000 3500 4000 4500 5000 5500 6000 6500 7000 7500 8000 9000 10000]
#define CAVE_LIGHTING 100 // The faint light in caves in percent [0 25 50 75 100 125 150 200 250 300 400 500]
#define GLOW_STRENGTH 100 // Glow of bright texels of light sources in percent [0 25 50 75 100 125 150 175 200 250 300]

// Light colours.
#define LIGHT_MORNING_R 1.00 // Red of the sun and sky light at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_MORNING_G 1.00 // Green of the sun and sky light at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_MORNING_B 1.00 // Blue of the sun and sky light at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_MORNING_I 1.00 // Brightness of the sun and sky light at sunrise and sunset [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_NOON_R 1.00 // Red of the sun and sky light at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NOON_G 1.00 // Green of the sun and sky light at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NOON_B 1.00 // Blue of the sun and sky light at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NOON_I 1.00 // Brightness of the sun and sky light at noon [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_NIGHT_R 1.00 // Red of the sun and sky light at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NIGHT_G 1.00 // Green of the sun and sky light at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NIGHT_B 1.00 // Blue of the sun and sky light at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NIGHT_I 1.00 // Brightness of the sun and sky light at night [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_RAIN_R 1.00 // Red of the sun and sky light in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_RAIN_G 1.00 // Green of the sun and sky light in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_RAIN_B 1.00 // Blue of the sun and sky light in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_RAIN_I 1.00 // Brightness of the sun and sky light in rain [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_SPACE_R 1.00 // Red of the sun and sky light in orbit [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_SPACE_G 1.00 // Green of the sun and sky light in orbit [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_SPACE_B 1.00 // Blue of the sun and sky light in orbit [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_SPACE_I 1.00 // Brightness of the sun and sky light in orbit [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_NETHER_R 1.00 // Red of the sun and sky light in the Nether and other worlds without a sky [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NETHER_G 1.00 // Green of the sun and sky light in the Nether and other worlds without a sky [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NETHER_B 1.00 // Blue of the sun and sky light in the Nether and other worlds without a sky [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_NETHER_I 1.00 // Brightness of the sun and sky light in the Nether and other worlds without a sky [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define LIGHT_END_R 1.00 // Red of the sun and sky light in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_END_G 1.00 // Green of the sun and sky light in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_END_B 1.00 // Blue of the sun and sky light in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define LIGHT_END_I 1.00 // Brightness of the sun and sky light in the End [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]

// Block light.
#define BLOCK_LIGHT_R 1.00 // Red of torches, fire, lava and other warm light, lamps keep their colours [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define BLOCK_LIGHT_G 1.00 // Green of torches, fire, lava and other warm light, lamps keep their colours [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define BLOCK_LIGHT_B 1.00 // Blue of torches, fire, lava and other warm light, lamps keep their colours [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define BLOCK_LIGHT_I 1.00 // Brightness of every block light and the held light [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define BLOCK_LIGHT_CURVE 1.00 // How fast block light fades from its source, higher is faster [0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]

// Atmosphere colours.
#define ATM_MORNING_R 1.00 // Red of the sky, fog and haze at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_MORNING_G 1.00 // Green of the sky, fog and haze at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_MORNING_B 1.00 // Blue of the sky, fog and haze at sunrise and sunset [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_MORNING_I 1.00 // Brightness of the sky, fog and haze at sunrise and sunset [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define ATM_NOON_R 1.00 // Red of the sky, fog and haze at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NOON_G 1.00 // Green of the sky, fog and haze at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NOON_B 1.00 // Blue of the sky, fog and haze at noon [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NOON_I 1.00 // Brightness of the sky, fog and haze at noon [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define ATM_NIGHT_R 1.00 // Red of the sky, fog and haze at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NIGHT_G 1.00 // Green of the sky, fog and haze at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NIGHT_B 1.00 // Blue of the sky, fog and haze at night [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NIGHT_I 1.00 // Brightness of the sky, fog and haze at night [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define ATM_RAIN_R 1.00 // Red of the sky, fog and haze in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_RAIN_G 1.00 // Green of the sky, fog and haze in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_RAIN_B 1.00 // Blue of the sky, fog and haze in rain [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_RAIN_I 1.00 // Brightness of the sky, fog and haze in rain [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define ATM_NETHER_R 1.00 // Red of the sky, fog and haze in the Nether [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NETHER_G 1.00 // Green of the sky, fog and haze in the Nether [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NETHER_B 1.00 // Blue of the sky, fog and haze in the Nether [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_NETHER_I 1.00 // Brightness of the sky, fog and haze in the Nether [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define ATM_END_R 1.00 // Red of the sky, fog and haze in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_END_G 1.00 // Green of the sky, fog and haze in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_END_B 1.00 // Blue of the sky, fog and haze in the End [0.50 0.55 0.60 0.65 0.70 0.75 0.80 0.85 0.90 0.95 1.00 1.10 1.20 1.30 1.40 1.50 1.60 1.70 1.80 1.90 2.00]
#define ATM_END_I 1.00 // Brightness of the sky, fog and haze in the End [0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]

// Clouds.
#define CLOUD_LAYER_SPACING 96 // Blocks between the soft cloud layers [48 64 80 96 112 128 160 192 256]
#define CLOUD_SHADOWS 75 // Light a full cloud takes away from the ground in percent, 0 turns cloud shadows off [0 25 50 75 90 100]
#define CLOUD_R 100 // Red of the clouds in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]
#define CLOUD_G 100 // Green of the clouds in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]
#define CLOUD_B 100 // Blue of the clouds in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]

// Haze and weather.
#define HAZE_STRENGTH 100 // Thickness of the haze in percent, 0 turns it off [0 25 50 75 100 125 150 200 250 300 400]
#define HAZE_ALTITUDE 63 // Height in blocks below which the haze stops thickening [0 16 32 48 56 60 63 64 68 72 80 96 112 128]
#define RAIN_WETNESS 100 // Shine of wet surfaces in rain in percent [0 25 50 75 100 125 150 200]

// Water.
#define WATER_R 100 // Red of the water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]
#define WATER_G 100 // Green of the water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]
#define WATER_B 100 // Blue of the water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150 160 170 180 190 200 220 240 260 280 300]
#define WATER_OPACITY 100 // Opacity of the water surface in percent [25 50 75 100 125 150 200 300 400]
#define WATER_FOG 100 // How fast the view into water fades with depth in percent [25 50 75 100 125 150 200 300 400]
#define WATER_FOAM_STRENGTH 100 // Shore foam in percent [0 25 50 75 100 125 150 200]
#define WATER_WAVES 100 // Wave strength and bobbing in percent [0 25 50 75 100 125 150 200 300]
#define WATER_WAVE_SPEED 1.00 // Speed of water waves [0.00 0.25 0.50 0.75 1.00 1.25 1.50 1.75 2.00 2.50 3.00]
#define UNDERWATER_FOG 100 // Fog density under water in percent [25 50 75 100 125 150 200 300]
#define UNDERWATER_R 100 // Red of the water fog under water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150]
#define UNDERWATER_G 100 // Green of the water fog under water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150]
#define UNDERWATER_B 100 // Blue of the water fog under water in percent [25 30 35 40 45 50 55 60 65 70 75 80 85 90 95 100 110 120 130 140 150]

// Waving.
#define WAVING_LEAVES // Leaves and vines sway too
//#define WAVING_INDOORS // Plants sway under roofs and in caves too (vacuum still keeps them still)
#define WAVING_STRENGTH 1.00 // Plant sway strength [0.25 0.50 0.75 1.00 1.25 1.50 1.75 2.00 2.50 3.00]
#define WAVING_SPEED 1.00 // Plant sway speed [0.00 0.25 0.50 0.75 1.00 1.25 1.50 1.75 2.00 2.50 3.00]
#define WAVING_RAIN 100 // Extra sway in rain in percent [0 25 50 75 100 150 200]

// Nether and End.
#define NETHER_SMOKE_STRENGTH 100 // Thickness of the Nether smoke in percent [25 50 75 100 125 150 200 300]
#define NETHER_SMOKE_ALTITUDE 28 // Height of the thickest smoke in blocks [0 8 16 20 24 28 32 40 48 64 80 96]
#define NETHER_SMOKE_HEIGHT 200 // Blocks the smoke thins out over [50 100 150 200 250 300 400]
#define NETHER_VIEW_LIMIT 256.0 // Distance in blocks where the Nether's fog is full [96.0 128.0 160.0 192.0 224.0 256.0 320.0 384.0 512.0]
#define END_BEAM_STRENGTH 1.00 // Brightness of the End beams [0.00 0.25 0.50 0.75 1.00 1.25 1.50 1.75 2.00 2.50 3.00]
#define END_BEAM_ALTITUDE 68 // Height of the middle of the beam band in blocks [0 16 32 48 56 60 64 68 72 80 96 128 160 192]
#define END_STAR_STRENGTH 1.00 // Brightness of the End stars [0.00 0.25 0.50 0.75 1.00 1.25 1.50 1.75 2.00 2.50 3.00]

// Image.
#define TM_EXPOSURE 1.00 // Image exposure [0.40 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00 2.50 3.00]
#define TM_CONTRAST 1.00 // Image contrast [0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]
#define TM_SATURATION 1.00 // Image saturation [0.00 0.25 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]
#define TM_VIBRANCE 1.00 // Image vibrance, boosts dull colours more than vivid ones [0.00 0.25 0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]
#define TM_DARK_DESATURATION 0.00 // Desaturation of dark colours [0.00 0.10 0.20 0.30 0.40 0.50 0.60 0.70 0.80 0.90 1.00]
#define TM_WHITE_PATH 1.00 // How much bright colours turn white, 0 keeps their hue [0.00 0.25 0.50 0.75 1.00]

// Colour grading.
//#define COLOR_GRADING // Custom colour mixing and curves
#define GRADE_RR 100 // Share of input red in output red in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_RG 0 // Share of input green in output red in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_RB 0 // Share of input blue in output red in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_GR 0 // Share of input red in output green in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_GG 100 // Share of input green in output green in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_GB 0 // Share of input blue in output green in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_BR 0 // Share of input red in output blue in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_BG 0 // Share of input green in output blue in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_BB 100 // Share of input blue in output blue in percent [0 10 20 30 40 50 60 70 80 90 100 110 120 130 140 150 175 200 250 300]
#define GRADE_RC 1.00 // Curve of output red, above 1 brightens [0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]
#define GRADE_GC 1.00 // Curve of output green, above 1 brightens [0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]
#define GRADE_BC 1.00 // Curve of output blue, above 1 brightens [0.50 0.60 0.70 0.80 0.90 1.00 1.10 1.20 1.30 1.40 1.50 1.75 2.00]

const int shadowMapResolution = 2048; // Shadow map size in texels [1024 2048 3072 4096]
const float shadowDistance = 128.0; // Shadow range in blocks [64.0 96.0 128.0 160.0 192.0 256.0 320.0 384.0 512.0]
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
