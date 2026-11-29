package com.hbm.particle;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class ParticleFirefly extends EntityFX {

	// Firefly palette: yellow-green, green, cyan, amber.
	private static final float[][] PALETTE = new float[][] {
		{ 0.70F, 1.00F, 0.30F },
		{ 0.30F, 1.00F, 0.40F },
		{ 0.35F, 0.85F, 1.00F },
		{ 1.00F, 0.70F, 0.20F }
	};

	private float colorPhase; // per-particle palette start
	private float wanderPhase; // per-particle drift direction
	private float hoverPhase; // per-particle vertical wobble

	public ParticleFirefly(World world, double x, double y, double z) {
		super(world, x, y, z);
		this.particleMaxAge = 80 + rand.nextInt(81); // 4 to 8 seconds
		this.particleScale = 1F / 32F + rand.nextFloat() * (1F / 24F - 1F / 32F);
		this.particleGravity = 0F;
		this.noClip = true;
		this.colorPhase = rand.nextFloat() * PALETTE.length;
		this.wanderPhase = rand.nextFloat() * (float) (Math.PI * 2D);
		this.hoverPhase = rand.nextFloat() * (float) (Math.PI * 2D);
	}

	@Override
	public int getFXLayer() {
		return 3;
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;

		if(this.particleAge++ >= this.particleMaxAge) {
			this.setDead();
			return;
		}

		// Slow circular drift with a hovering vertical wobble. Moved by hand so cave walls never snag it.
		double angle = this.particleAge * 0.02D + this.wanderPhase;
		double speed = 0.006F * (0.35D + 0.65D * Math.abs(Math.sin(this.particleAge * 0.013D + this.hoverPhase))); // blocks per tick at full wander
		this.motionX = Math.cos(angle) * speed;
		this.motionZ = Math.sin(angle) * speed;
		this.motionY = Math.sin(this.particleAge * 0.035D + this.hoverPhase) * 0.003D;

		this.posX += this.motionX;
		this.posY += this.motionY;
		this.posZ += this.motionZ;
	}

	@Override
	public void renderParticle(Tessellator tess, float interp, float x, float y, float z, float tx, float tz) {
		float life = (this.particleAge + interp) / (float) this.particleMaxAge;
		float alpha = 1F;
		if(life < 0.2F) alpha = life / 0.2F;
		else if(life > 0.8F) alpha = (1F - life) / 0.2F;
		if(alpha <= 0F) return;

		float cycle = (this.particleAge + interp) * 0.02F + this.colorPhase; // palette entries per tick
		int index = (int) cycle % PALETTE.length;
		int next = (index + 1) % PALETTE.length;
		float mix = cycle - (float) (int) cycle;
		mix = mix * mix * (3F - 2F * mix);

		float red = PALETTE[index][0] + (PALETTE[next][0] - PALETTE[index][0]) * mix;
		float green = PALETTE[index][1] + (PALETTE[next][1] - PALETTE[index][1]) * mix;
		float blue = PALETTE[index][2] + (PALETTE[next][2] - PALETTE[index][2]) * mix;

		float pX = (float) (this.prevPosX + (this.posX - this.prevPosX) * (double) interp - interpPosX);
		float pY = (float) (this.prevPosY + (this.posY - this.prevPosY) * (double) interp - interpPosY);
		float pZ = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * (double) interp - interpPosZ);
		float size = this.particleScale;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0F);
		GL11.glDepthMask(false);

		tess.startDrawingQuads();
		tess.setBrightness(0xF000F0);
		tess.setColorRGBA_F(red, green, blue, alpha);
		tess.addVertex(pX - x * size - tx * size, pY - y * size, pZ - z * size - tz * size);
		tess.addVertex(pX - x * size + tx * size, pY + y * size, pZ - z * size + tz * size);
		tess.addVertex(pX + x * size + tx * size, pY + y * size, pZ + z * size + tz * size);
		tess.addVertex(pX + x * size - tx * size, pY - y * size, pZ + z * size - tz * size);
		tess.draw();

		GL11.glDepthMask(true);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}
}
