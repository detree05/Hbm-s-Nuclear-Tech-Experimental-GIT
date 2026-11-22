/**
 * Adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
 *
 * MIT License
 *
 * Copyright (c) 2021 lwhrvw
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.hbm.render.world.sky;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class SkyCatalog {

	public static final double MAGNITUDE_LIMIT = 7.0D;

	private static final ResourceLocation GLOBULAR_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/deepsky/globular.png");

	private static SkyCatalog instance;

	private final List<CatalogStar> stars = new ArrayList<CatalogStar>();
	private final List<DeepSkyObject> deepSkyObjects = new ArrayList<DeepSkyObject>();

	public static SkyCatalog get() {
		if(instance == null) {
			long timestamp = System.currentTimeMillis();
			instance = new SkyCatalog();
			instance.load();
			MainRegistry.logger.info("[Sky] Loaded " + instance.stars.size() + " stars and " + instance.deepSkyObjects.size() + " deep-sky objects in " + (System.currentTimeMillis() - timestamp) + "ms");
		}

		return instance;
	}

	public List<CatalogStar> getStars() {
		return Collections.unmodifiableList(this.stars);
	}

	public List<DeepSkyObject> getDeepSkyObjects() {
		return Collections.unmodifiableList(this.deepSkyObjects);
	}

	private void load() {
		loadStars();
		loadDeepSky();
		Collections.sort(this.stars, new Comparator<CatalogStar>() {
			@Override
			public int compare(CatalogStar first, CatalogStar second) {
				return Float.compare(first.magnitude, second.magnitude);
			}
		});
	}

	private void loadStars() {
		for(String path : readIndex("sky/stars.index")) {
			InputStream stream = null;

			try {
				stream = open(new ResourceLocation(RefStrings.MODID, "sky/stars/" + path));
				JsonElement root = new JsonParser().parse(new InputStreamReader(stream, "UTF-8"));

				if(root == null || !root.isJsonArray()) {
					MainRegistry.logger.warn("[Sky] Skipping star file " + path + ": not a JSON array");
					continue;
				}

				for(JsonElement element : root.getAsJsonArray()) {
					loadStar(element);
				}
			} catch(Exception e) {
				MainRegistry.logger.warn("[Sky] Skipping star file " + path + ": " + e.getMessage());
			} finally {
				close(stream);
			}
		}
	}

	private void loadStar(JsonElement element) {
		if(element == null || !element.isJsonObject()) return;

		JsonObject obj = element.getAsJsonObject();
		if(!"star".equals(getString(obj, "type", "star"))) return;

		JsonObject position = getObject(obj, "position");
		if(position == null) return;

		String positionType = getString(position, "type", "equatorial");
		if(!"equatorial".equals(positionType)) return;

		double plx = getDouble(position, "plx", 0.0D);
		if(plx <= 0.0D) return;

		double ra = SkyCoordinates.parseRightAscension(position.get("ra"));
		double dec = SkyCoordinates.parseAngle(position.get("de"));
		// Astrocraft stores the absolute magnitude as M plus a correction B
		double absoluteMagnitude = getDouble(obj, "M", 0.0D) + getDouble(obj, "B", 0.0D);
		double magnitude = absoluteMagnitude + 5.0D * (Math.log10(1000.0D / plx) - 1.0D);

		double hex = getDouble(obj, "hex", 0.0D);
		double temp = getDouble(obj, "temp", 0.0D);
		double bvIndex = getDouble(obj, "bvi", 0.0D);
		float[] color;

		if(hex > 0.0D) {
			color = StarColors.fromHex((int)hex);
		} else if(temp > 0.0D) {
			color = StarColors.fromTemperature(temp);
		} else {
			color = StarColors.fromIndex(bvIndex);
		}

		double[] direction = SkyCoordinates.equatorialToSky(ra, dec);
		this.stars.add(new CatalogStar((float)direction[0], (float)direction[1], (float)direction[2], (float)magnitude, color[0], color[1], color[2]));
	}

	private void loadDeepSky() {
		for(String path : readIndex("sky/deepsky.index")) {
			InputStream stream = null;

			try {
				stream = open(new ResourceLocation(RefStrings.MODID, "sky/deepsky/" + path));
				JsonElement root = new JsonParser().parse(new InputStreamReader(stream, "UTF-8"));

				if(root == null) continue;

				if(root.isJsonArray()) {
					for(JsonElement element : root.getAsJsonArray()) {
						loadDeepSkyObject(element);
					}
				} else {
					loadDeepSkyObject(root);
				}
			} catch(Exception e) {
				MainRegistry.logger.warn("[Sky] Skipping deep-sky file " + path + ": " + e.getMessage());
			} finally {
				close(stream);
			}
		}
	}

	private void loadDeepSkyObject(JsonElement element) {
		if(element == null || !element.isJsonObject()) return;

		JsonObject obj = element.getAsJsonObject();
		String type = getString(obj, "type", DeepSkyObject.TYPE_NEBULA);

		if("compact_star_file".equals(type)) {
			loadCompactStarFile(obj);
			return;
		}

		double ra = SkyCoordinates.parseRightAscension(obj.get("right_ascension"));
		double dec = SkyCoordinates.parseAngle(obj.get("declination"));
		double orientation = SkyCoordinates.parseAngle(obj.get("orientation"));
		float magnitude = (float)getDouble(obj, "magnitude", 0.0D);
		double[] direction = SkyCoordinates.equatorialToSky(ra, dec);

		if(DeepSkyObject.TYPE_SKYBOX.equals(type)) {
			JsonObject textures = getObject(obj, "textures");
			ResourceLocation[] skybox = new ResourceLocation[6];

			if(textures != null) {
				skybox[DeepSkyObject.PZ] = parseTexture(textures.get("pz"));
				skybox[DeepSkyObject.NZ] = parseTexture(textures.get("nz"));
				skybox[DeepSkyObject.PY] = parseTexture(textures.get("py"));
				skybox[DeepSkyObject.NY] = parseTexture(textures.get("ny"));
				skybox[DeepSkyObject.PX] = parseTexture(textures.get("px"));
				skybox[DeepSkyObject.NX] = parseTexture(textures.get("nx"));
			}

			this.deepSkyObjects.add(new DeepSkyObject(type, (float)direction[0], (float)direction[1], (float)direction[2], (float)ra, (float)dec, 0.0F, 0.0F, (float)orientation, magnitude, 0.0F, 0.0F, null, skybox));
			return;
		}

		if(DeepSkyObject.TYPE_GLOBULAR.equals(type)) {
			float bvIndex = (float)getDouble(obj, "bvindex", 0.0D);
			float hmRadius = (float)SkyCoordinates.parseAngle(obj.get("hmradius"));
			ResourceLocation texture = parseTexture(obj.get("texture"));

			if(texture == null) texture = GLOBULAR_TEXTURE;

			this.deepSkyObjects.add(new DeepSkyObject(type, (float)direction[0], (float)direction[1], (float)direction[2], (float)ra, (float)dec, 0.0F, 0.0F, (float)orientation, magnitude, bvIndex, hmRadius, texture, null));
			return;
		}

		ResourceLocation texture = parseTexture(obj.get("texture"));
		if(texture == null) return;

		float width = (float)SkyCoordinates.parseAngle(obj.get("width"));
		float height = (float)SkyCoordinates.parseAngle(obj.get("height"));
		this.deepSkyObjects.add(new DeepSkyObject(type, (float)direction[0], (float)direction[1], (float)direction[2], (float)ra, (float)dec, width, height, (float)orientation, magnitude, 0.0F, 0.0F, texture, null));
	}

	private void loadCompactStarFile(JsonObject obj) {
		String data = getString(obj, "data", null);
		if(data == null) return;

		double baseMagnitude = getDouble(obj, "magnitude", 0.0D);
		double magnitudeLimit = getDouble(obj, "magnitudeLimit", MAGNITUDE_LIMIT);
		double[] palette = parseDoubleArray(obj.get("color_palette"));
		long scatterSeed = (long)getDouble(obj, "scatter_seed", 0.0D);
		double raScatter = getDouble(obj, "right_ascension_scatter", 0.0D);
		double decScatter = getDouble(obj, "declination_scatter", 0.0D);
		double magnitudeScatter = getDouble(obj, "magnitude_scatter", 0.0D);

		if(palette == null || palette.length == 0) return;

		InputStream stream = null;

		try {
			stream = open(resourceLocation(data));
			List<CatalogStar> loaded = loadCompactStars(stream, baseMagnitude, magnitudeLimit, palette, scatterSeed, raScatter, decScatter, magnitudeScatter);
			this.stars.addAll(loaded);
		} catch(Exception e) {
			MainRegistry.logger.warn("[Sky] Skipping compact star file " + data + ": " + e.getMessage());
		} finally {
			close(stream);
		}
	}

	private static List<CatalogStar> loadCompactStars(InputStream stream, double baseMagnitude, double magnitudeLimit, double[] palette, long scatterSeed, double raScatter, double decScatter, double magnitudeScatter) {
		List<CatalogStar> loaded = new ArrayList<CatalogStar>();
		DataInputStream input = new DataInputStream(stream);
		Random rand = new Random(scatterSeed);
		int morton = 0;

		try {
			while(true) {
				int app = input.readUnsignedByte();
				int mc = app % 32;
				int cc = app / 32;
				int delta = loadLEB128(input);
				morton += delta;

				int px = 0;
				int py = 0;
				for(int i = 0; i < 14; i++) {
					py += (morton & 1 << i * 2) >> i;
					px += (morton & 1 << i * 2 + 1) >> i + 1;
				}

				if(cc < 0 || cc >= palette.length) continue;

				float[] color = StarColors.fromIndex(palette[cc]);
				float magnitude = (float)((double)mc / 32.0D * (magnitudeLimit - baseMagnitude) + baseMagnitude + rand.nextFloat() * magnitudeScatter);
				double rightAscension = (double)px / 16384.0D * 360.0D + rand.nextFloat() * raScatter;
				double declination = (double)py / 16384.0D * 180.0D - 90.0D + rand.nextFloat() * decScatter;

				if(magnitude > MAGNITUDE_LIMIT) continue;

				double[] direction = SkyCoordinates.equatorialToSky(rightAscension, declination);
				loaded.add(new CatalogStar((float)direction[0], (float)direction[1], (float)direction[2], magnitude, color[0], color[1], color[2]));
			}
		} catch(EOFException e) {
		} catch(Exception e) {
			MainRegistry.logger.warn("[Sky] Failed to read compact star data: " + e.getMessage());
			loaded.clear();
		}

		return loaded;
	}

	private static int loadLEB128(DataInputStream input) throws IOException {
		int byteValue = input.readUnsignedByte();
		if(byteValue >= 128) return byteValue - 128 + loadLEB128(input) * 128;
		return byteValue;
	}

	private static List<String> readIndex(String path) {
		List<String> entries = new ArrayList<String>();
		InputStream stream = null;

		try {
			stream = open(new ResourceLocation(RefStrings.MODID, path));
			BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
			String line;

			while((line = reader.readLine()) != null) {
				line = line.trim();
				if(!line.isEmpty()) entries.add(line);
			}
		} catch(Exception e) {
			MainRegistry.logger.error("[Sky] Failed to read index " + path + ": " + e.getMessage());
		} finally {
			close(stream);
		}

		return entries;
	}

	private static InputStream open(ResourceLocation location) throws IOException {
		return Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
	}

	private static void close(InputStream stream) {
		if(stream == null) return;

		try {
			stream.close();
		} catch(Exception e) {
		}
	}

	private static ResourceLocation resourceLocation(String path) {
		if(path.indexOf(':') >= 0) return new ResourceLocation(path);
		return new ResourceLocation(RefStrings.MODID, path);
	}

	private static ResourceLocation parseTexture(JsonElement element) {
		if(element == null || element.isJsonNull()) return null;

		try {
			return resourceLocation(element.getAsString());
		} catch(Exception e) {
			return null;
		}
	}

	private static double[] parseDoubleArray(JsonElement element) {
		if(element == null || !element.isJsonArray()) return null;

		JsonArray array = element.getAsJsonArray();
		double[] values = new double[array.size()];

		for(int i = 0; i < array.size(); i++) {
			values[i] = SkyCoordinates.toDouble(array.get(i), 0.0D);
		}

		return values;
	}

	private static JsonObject getObject(JsonObject obj, String key) {
		JsonElement element = obj.get(key);
		return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
	}

	private static double getDouble(JsonObject obj, String key, double fallback) {
		return SkyCoordinates.toDouble(obj.get(key), fallback);
	}

	private static String getString(JsonObject obj, String key, String fallback) {
		JsonElement element = obj.get(key);
		if(element == null || element.isJsonNull()) return fallback;

		try {
			return element.getAsString();
		} catch(Exception e) {
			return fallback;
		}
	}
}
