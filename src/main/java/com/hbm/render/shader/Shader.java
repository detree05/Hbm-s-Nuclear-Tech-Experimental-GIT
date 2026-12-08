package com.hbm.render.shader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

public class Shader {

	private int shader;
	private int vertexShader;
	private int fragmentShader;

	private boolean hasLoaded = false;

	private List<Uniform> uniforms = new ArrayList<>(2);

	private HashMap<String, Integer> uniformLocations = new HashMap<>();

	private int previousProgram;
	private static int boundProgram;

	public Shader(int shader) {
		this.shader = shader;
		this.hasLoaded = shader != 0;
	}

	@SideOnly(Side.CLIENT)
	public Shader(ResourceLocation fragment) {
		this(new ResourceLocation(RefStrings.MODID, "shaders/default.vert"), fragment);
	}

	@SideOnly(Side.CLIENT)
	public Shader(ResourceLocation vertex, ResourceLocation fragment) {
		int program = 0;
		int vertexId = 0;
		int fragmentId = 0;

		try {
			vertexId = loadShader(vertex, GL20.GL_VERTEX_SHADER);
			fragmentId = loadShader(fragment, GL20.GL_FRAGMENT_SHADER);

			program = GL20.glCreateProgram();
			GL20.glAttachShader(program, vertexId);
			GL20.glAttachShader(program, fragmentId);
			GL20.glLinkProgram(program);

			if(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
				throw new RuntimeException("Failed to link shader program: " + GL20.glGetProgramInfoLog(program, 1024));
			}

			this.shader = program;
			this.vertexShader = vertexId;
			this.fragmentShader = fragmentId;
			this.hasLoaded = true;
		} catch(RuntimeException ex) {
			MainRegistry.logger.error("Shader failed to load, disabling it: " + fragment);
			MainRegistry.logger.catching(ex);

			if(program != 0) {
				GL20.glDeleteProgram(program);
			}
			if(vertexId != 0) {
				GL20.glDeleteShader(vertexId);
			}
			if(fragmentId != 0) {
				GL20.glDeleteShader(fragmentId);
			}

			this.shader = 0;
			this.hasLoaded = false;
		}
	}

	@SideOnly(Side.CLIENT)
	private int loadShader(ResourceLocation location, int type) {
		String source = loadResource(location);
		int id = GL20.glCreateShader(type);
		GL20.glShaderSource(id, source);
		GL20.glCompileShader(id);

		if(GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
			// COMPAT(Angelica): its core-profile shader translation has no gl_ClipVertex, so retry without it
			if(source.contains("gl_ClipVertex")) {
				GL20.glDeleteShader(id);

				String stripped = Arrays.stream(source.split("\n", -1))
						.filter(line -> !line.contains("gl_ClipVertex"))
						.collect(Collectors.joining("\n"));

				id = GL20.glCreateShader(type);
				GL20.glShaderSource(id, stripped);
				GL20.glCompileShader(id);

				if(GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) != GL11.GL_FALSE) {
					MainRegistry.logger.warn("Shader " + location + " uses gl_ClipVertex, which the current GL context does not support; clip planes will not apply to this shader.");
					return id;
				}

				String log = GL20.glGetShaderInfoLog(id, 1024);
				GL20.glDeleteShader(id);
				throw new RuntimeException("Failed to compile shader " + location + ": " + log);
			}

			String log = GL20.glGetShaderInfoLog(id, 1024);
			GL20.glDeleteShader(id);
			throw new RuntimeException("Failed to compile shader " + location + ": " + log);
		}

		return id;
	}

	@SideOnly(Side.CLIENT)
	private String loadResource(ResourceLocation location) {
		try {
			IResource res = Minecraft.getMinecraft().getResourceManager().getResource(location);
			return loadResource(res.getInputStream());
		} catch(IOException e) {
			throw new RuntimeException("IO exception reading shader " + location, e);
		}
	}

	@SideOnly(Side.CLIENT)
	private String loadResource(InputStream in) {
		try(BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			return reader.lines().collect(Collectors.joining("\n"));
		} catch(Exception e) {
			throw new RuntimeException("Error reading shader file", e);
		}
	}

	public Shader withUniforms(Uniform... uniforms) {
		for(Uniform u : uniforms) {
			this.uniforms.add(u);
		}
		return this;
	}

	public void use() {
		if(!ShaderManager.enableShaders || !hasLoaded)
			return;

		previousProgram = boundProgram;
		GL20.glUseProgram(shader);
		boundProgram = shader;

		for(Uniform u : uniforms) {
			u.apply(shader);
		}
	}

	public void stop() {
		if(!hasLoaded)
			return;

		GL20.glUseProgram(previousProgram);
		boundProgram = previousProgram;
	}

	public void release() {
		GL20.glUseProgram(0);
		boundProgram = 0;
	}

	public void cleanup() {
		if(!hasLoaded)
			return;

		GL20.glDetachShader(shader, vertexShader);
		GL20.glDetachShader(shader, fragmentShader);
		GL20.glDeleteShader(vertexShader);
		GL20.glDeleteShader(fragmentShader);
		GL20.glDeleteProgram(shader);

		this.shader = 0;
		this.hasLoaded = false;
	}

	public boolean isLoaded() {
		return hasLoaded;
	}

	public int getUniformLocation(String name) {
		if(!hasLoaded) return 0;
		return uniformLocations.computeIfAbsent(name, n -> GL20.glGetUniformLocation(shader, n));
	}

	public void setUniform1f(String name, float value) {
		if(!hasLoaded) return;
		GL20.glUniform1f(getUniformLocation(name), value);
	}

	public void setUniform1f(int location, float value) {
		if(!hasLoaded) return;
		GL20.glUniform1f(location, value);
	}

	public void setUniform1i(String name, int value) {
		if(!hasLoaded) return;
		GL20.glUniform1i(getUniformLocation(name), value);
	}

	public void setUniform1i(int location, int value) {
		if(!hasLoaded) return;
		GL20.glUniform1i(location, value);
	}

	public void setUniform2f(String name, float x, float y) {
		if(!hasLoaded) return;
		GL20.glUniform2f(getUniformLocation(name), x, y);
	}

	public void setUniform2f(int location, float x, float y) {
		if(!hasLoaded) return;
		GL20.glUniform2f(location, x, y);
	}

	public void setUniform3f(String name, float x, float y, float z) {
		if(!hasLoaded) return;
		GL20.glUniform3f(getUniformLocation(name), x, y, z);
	}

	public void setUniform3f(int location, float x, float y, float z) {
		if(!hasLoaded) return;
		GL20.glUniform3f(location, x, y, z);
	}

	public void setUniform4f(String name, float x, float y, float z, float w) {
		if(!hasLoaded) return;
		GL20.glUniform4f(getUniformLocation(name), x, y, z, w);
	}

	public void setUniform4f(int location, float x, float y, float z, float w) {
		if(!hasLoaded) return;
		GL20.glUniform4f(location, x, y, z, w);
	}

	public int getShaderId() {
		return shader;
	}
}
