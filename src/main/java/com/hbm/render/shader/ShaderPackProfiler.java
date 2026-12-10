package com.hbm.render.shader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

import com.hbm.main.MainRegistry;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

/**
 * Measures the CPU and GPU time of a frame and shows them on screen while the debug overlay is on.
 *
 * The GPU numbers are the GPU timeline between five timestamp marks: RenderTickEvent START (P0),
 * the start and end of the NTM sky (P1, P2), RenderWorldLastEvent (P3), where Angelica has just run
 * its composite and final passes, and RenderTickEvent END (P4). They show the real GPU cost only
 * while the frame is GPU-bound, which the lag tells: the GPU clock is read when P0 is issued and
 * compared with when the GPU reaches P0.
 *
 * Client render thread only.
 */
@SideOnly(Side.CLIENT)
public class ShaderPackProfiler {

	// Names of the pack effects in the bit order of lib/hbm_params.glsl HBM_PROFILE_*.
	private static final String[] EFFECTS = {
		"soft clouds",
		"LOD screen shadows",
		"water reflections",
		"water caustics",
		"shadow filter",
		"shadow map reads",
		"bloom",
		"Nether smoke and End beams",
		"waving"
	};

	private static final int SLOTS = 4;
	private static final int MARKS = 5;
	private static final int HISTORY = 60;
	private static final int WARMUP_FRAMES = 30;
	private static final int RUN_STATES = EFFECTS.length + 3;
	private static final int ALL_MASK = (1 << EFFECTS.length) - 1;
	private static final int VALUE_COUNT = 8;
	private static final int V_FRAME = 0;
	private static final int V_CPU = 1;
	private static final int V_GPU = 2;
	private static final int V_SHADOWS = 3;
	private static final int V_SKY = 4;
	private static final int V_WORLD = 5;
	private static final int V_GUI = 6;
	private static final int V_LAG = 7;
	private static final double GPU_BOUND_LAG_MS = 1.0D;

	private static final int MARK_START = 0;
	private static final int MARK_SKY_BEGIN = 1;
	private static final int MARK_SKY_END = 2;
	private static final int MARK_WORLD_LAST = 3;
	private static final int MARK_END = 4;

	// Below the constants: the constructor sizes stateMedian with RUN_STATES, which is only set once EFFECTS is.
	public static final ShaderPackProfiler INSTANCE = new ShaderPackProfiler();

	/** True while the overlay is shown; /ntmshaderprofile toggles it. */
	public boolean overlay;

	private final FrameSample[] history = new FrameSample[HISTORY];
	private int historyCount;
	private int historyNext;

	private boolean runActive;
	private int runFrames;
	private int runState;
	private int runWarmup;
	private int runCollected;
	private double[][] runSamples;
	private final double[][] stateMedian = new double[RUN_STATES][VALUE_COUNT];
	private String runWhere;

	private final long[] slotFrame = new long[SLOTS];
	private final long[] cpuStart = new long[SLOTS];
	private final long[] cpuEnd = new long[SLOTS];
	private final double[] frameMs = new double[SLOTS];
	private final long[] gpuIssue = new long[SLOTS];
	private final int[] slotMask = new int[SLOTS];
	private final int[] issued = new int[SLOTS];

	private int[] queryIds;
	private long nextFrame;
	private int currentSlot = -1;
	private boolean currentActive;
	private boolean gpuTiming;

	private ShaderPackProfiler() {
		Arrays.fill(slotFrame, -1L);
	}

	@SubscribeEvent
	public void onRenderTick(TickEvent.RenderTickEvent event) {
		if(event.phase == TickEvent.Phase.START) {
			startFrame();
		} else {
			endFrame();
		}
	}

	/** Starts the NTM sky section; only the first call in a frame issues the mark. */
	public void skyBegin() {
		if(!currentActive) return;
		if((issued[currentSlot] & (1 << MARK_SKY_BEGIN)) != 0) return;
		issue(currentSlot, MARK_SKY_BEGIN);
	}

	/** Ends the NTM sky section; the last call in a frame wins. */
	public void skyEnd() {
		if(!currentActive) return;
		if((issued[currentSlot] & (1 << MARK_SKY_BEGIN)) == 0) return;
		issue(currentSlot, MARK_SKY_END);
	}

	@SubscribeEvent
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		if(!currentActive) return;
		issue(currentSlot, MARK_WORLD_LAST);
	}

	@SubscribeEvent
	public void onRenderOverlay(RenderGameOverlayEvent.Text event) {
		if(!overlay) return;
		Minecraft mc = Minecraft.getMinecraft();

		List<String> lines = event.left;
		boolean gpu = gpuTiming;

		boolean packInUse = ShaderPackCompat.isShaderPackInUse();
		String header = "NTM profiler: pack " + (packInUse ? "on" : "off") + ", " + mc.displayWidth + "x" + mc.displayHeight;
		if(packInUse) header += ShaderPackCompat.isShadowCullingAligned() ? ", shadow culling advanced" : ", shadow culling distance";
		if(!gpu) header += EnumChatFormatting.YELLOW + " no GPU timer" + EnumChatFormatting.RESET;
		if(mc.gameSettings.enableVsync) header += EnumChatFormatting.RED + " vsync on" + EnumChatFormatting.RESET;
		if(mc.isFramerateLimitBelowMax()) header += EnumChatFormatting.RED + " FPS limit " + mc.gameSettings.limitFramerate + EnumChatFormatting.RESET;
		lines.add(header);

		if(runActive) {
			lines.add("Run " + (runState + 1) + "/" + RUN_STATES + ": " + stateName(runState) + ", " + runCollected + "/" + runFrames);
		}

		if(historyCount == 0) return;

		double[] sums = new double[VALUE_COUNT];
		double maxFrame = 0.0D;

		for(int i = 0; i < historyCount; i++) {
			FrameSample entry = history[i];
			for(int v = 0; v < VALUE_COUNT; v++) sums[v] += entry.values[v];
			if(entry.values[V_FRAME] > maxFrame) maxFrame = entry.values[V_FRAME];
		}
		for(int v = 0; v < VALUE_COUNT; v++) sums[v] /= historyCount;

		double frame = sums[V_FRAME];
		double cpu = sums[V_CPU];
		double gpuMs = sums[V_GPU];
		double shadows = sums[V_SHADOWS];
		double sky = sums[V_SKY];
		double world = sums[V_WORLD];
		double gui = sums[V_GUI];
		double lag = sums[V_LAG];

		long fps = frame > 0.0D ? Math.round(1000.0D / frame) : 0L;
		String stats = "Frame " + ms(frame) + " ms (max " + ms(maxFrame) + "), " + fps + " FPS, CPU " + ms(cpu) + " ms";
		if(gpu) {
			stats += ", GPU " + ms(gpuMs) + " ms, lag " + ms(lag) + " ms: " + (lag > GPU_BOUND_LAG_MS ? "GPU-bound" : "CPU-bound, GPU costs hidden");
		}
		lines.add(stats);

		if(gpu) {
			lines.add("GPU: shadows+setup " + ms(shadows) + ", NTM sky " + ms(sky) + ", world+post " + ms(world) + ", GUI " + ms(gui) + " ms");
		}

		if(ShaderPackParams.profileMask != 0) {
			lines.add("Switched off: " + switchedOff());
		}
	}

	private void startFrame() {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null) {
			if(runActive) stopRun();
			currentActive = false;
			return;
		}
		if(!overlay && !runActive) return;

		ensureQueries();
		long now = System.nanoTime();
		long frame = nextFrame;

		// The previous frame gets its frame time now that the next one starts.
		long previous = frame - 1L;
		if(previous >= 0L) {
			int previousSlot = (int)(previous % SLOTS);
			if(slotFrame[previousSlot] == previous) frameMs[previousSlot] = (now - cpuStart[previousSlot]) / 1000000.0D;
		}

		readCompleted(frame);

		int slot = (int)(frame % SLOTS);
		slotFrame[slot] = frame;
		cpuStart[slot] = now;
		cpuEnd[slot] = 0L;
		frameMs[slot] = 0.0D;
		slotMask[slot] = ShaderPackParams.profileMask;
		issued[slot] = 0;
		currentSlot = slot;
		currentActive = true;
		nextFrame = frame + 1L;
		issue(slot, MARK_START);
		if(gpuTiming) {
			GL11.glFlush();
			gpuIssue[slot] = GL32.glGetInteger64(GL33.GL_TIMESTAMP);
		}
	}

	private void endFrame() {
		if(!currentActive) return;
		cpuEnd[currentSlot] = System.nanoTime();
		issue(currentSlot, MARK_END);
		currentActive = false;
	}

	private void readCompleted(long frame) {
		long completed = frame - 3L;
		if(completed < 0L) return;
		int slot = (int)(completed % SLOTS);
		if(slotFrame[slot] != completed || cpuEnd[slot] == 0L || frameMs[slot] <= 0.0D) return;

		double[] values = new double[VALUE_COUNT];

		if(gpuTiming) {
			int p4 = queryIds[queryIndex(slot, MARK_END)];
			if(GL15.glGetQueryObjecti(p4, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
				slotFrame[slot] = -1L; // dropped, never block
				return;
			}

			long start = GL33.glGetQueryObjecti64(queryIds[queryIndex(slot, MARK_START)], GL15.GL_QUERY_RESULT);
			long end = GL33.glGetQueryObjecti64(p4, GL15.GL_QUERY_RESULT);
			long skyBegin = (issued[slot] & (1 << MARK_SKY_BEGIN)) != 0 ? GL33.glGetQueryObjecti64(queryIds[queryIndex(slot, MARK_SKY_BEGIN)], GL15.GL_QUERY_RESULT) : start;
			long skyEnd = (issued[slot] & (1 << MARK_SKY_END)) != 0 ? GL33.glGetQueryObjecti64(queryIds[queryIndex(slot, MARK_SKY_END)], GL15.GL_QUERY_RESULT) : skyBegin;
			long worldLast = (issued[slot] & (1 << MARK_WORLD_LAST)) != 0 ? GL33.glGetQueryObjecti64(queryIds[queryIndex(slot, MARK_WORLD_LAST)], GL15.GL_QUERY_RESULT) : end;

			values[V_GPU] = (end - start) / 1000000.0D;
			values[V_SHADOWS] = (skyBegin - start) / 1000000.0D;
			values[V_SKY] = (skyEnd - skyBegin) / 1000000.0D;
			values[V_WORLD] = (worldLast - skyEnd) / 1000000.0D;
			values[V_GUI] = (end - worldLast) / 1000000.0D;
			values[V_LAG] = (start - gpuIssue[slot]) / 1000000.0D;
		}

		values[V_FRAME] = frameMs[slot];
		values[V_CPU] = (cpuEnd[slot] - cpuStart[slot]) / 1000000.0D;
		push(new FrameSample(values, slotMask[slot]));
		slotFrame[slot] = -1L;
	}

	private void push(FrameSample entry) {
		history[historyNext] = entry;
		historyNext = (historyNext + 1) % HISTORY;
		if(historyCount < HISTORY) historyCount++;
		onFrame(entry);
	}

	/** Feeds the A/B run with one completed frame. */
	private void onFrame(FrameSample entry) {
		if(!runActive) return;
		if(entry.mask != stateMask(runState)) return;

		if(runWarmup < WARMUP_FRAMES) {
			runWarmup++;
			return;
		}

		for(int v = 0; v < VALUE_COUNT; v++) runSamples[v][runCollected] = entry.values[v];
		runCollected++;

		if(runCollected < runFrames) return;

		for(int i = 0; i < VALUE_COUNT; i++) {
			stateMedian[runState][i] = median(runSamples[i], runCollected);
		}
		runState++;

		if(runState >= RUN_STATES) {
			finishRun();
		} else {
			beginState();
		}
	}

	public boolean isRunActive() {
		return runActive;
	}

	/** Starts the A/B run: each state gets the given number of samples after a warmup. */
	public void startRun(int frames) {
		Minecraft mc = Minecraft.getMinecraft();

		runActive = true;
		runFrames = frames;
		runSamples = new double[VALUE_COUNT][frames];
		runState = 0;
		overlay = true;

		runWhere = "dimension " + mc.theWorld.provider.dimensionId + ", player "
			+ MathHelper.floor_double(mc.thePlayer.posX) + " "
			+ MathHelper.floor_double(mc.thePlayer.posY) + " "
			+ MathHelper.floor_double(mc.thePlayer.posZ);

		beginState();
	}

	/** Aborts a run and leaves the pack as it was. */
	public void stopRun() {
		runActive = false;
		ShaderPackParams.profileMask = 0;
	}

	private void beginState() {
		runWarmup = 0;
		runCollected = 0;
		ShaderPackParams.profileMask = stateMask(runState);
	}

	private void finishRun() {
		stopRun();
		Minecraft mc = Minecraft.getMinecraft();

		double[] baseline = new double[VALUE_COUNT];
		for(int i = 0; i < VALUE_COUNT; i++) {
			baseline[i] = (stateMedian[0][i] + stateMedian[RUN_STATES - 1][i]) * 0.5D;
		}
		double[] allOff = stateMedian[RUN_STATES - 2];
		double drift = stateMedian[RUN_STATES - 1][V_GPU] - stateMedian[0][V_GPU];

		boolean gpu = gpuTiming;
		List<String> lines = new ArrayList<String>();
		List<String> warnings = new ArrayList<String>();

		String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
		lines.add("NTM shader pack profile " + time);
		lines.add(mc.displayWidth + "x" + mc.displayHeight + ", " + runWhere + ", " + runFrames + " frames per state");
		lines.add("Baseline: frame " + ms(baseline[V_FRAME]) + " ms, CPU " + ms(baseline[V_CPU]) + " ms, GPU " + ms(baseline[V_GPU]) + " ms, GPU lag " + ms(baseline[V_LAG]) + " ms; shadows+setup " + ms(baseline[V_SHADOWS]) + ", NTM sky " + ms(baseline[V_SKY]) + ", world+post " + ms(baseline[V_WORLD]) + ", GUI " + ms(baseline[V_GUI]) + " ms");

		Integer[] order = new Integer[EFFECTS.length];
		for(int i = 0; i < EFFECTS.length; i++) order[i] = i + 1;
		final int key = gpu ? V_GPU : V_FRAME;
		Arrays.sort(order, new Comparator<Integer>() {
			@Override
			public int compare(Integer a, Integer b) {
				double costA = baseline[key] - stateMedian[a][key];
				double costB = baseline[key] - stateMedian[b][key];
				return Double.compare(costB, costA);
			}
		});

		for(int i = 0; i < order.length; i++) {
			int state = order[i];
			lines.add(effectLine(EFFECTS[state - 1], state, baseline));
		}
		lines.add(effectLine("all off", RUN_STATES - 2, baseline));
		lines.add("Drift: GPU " + ms(drift) + " ms (" + percent(drift, baseline[V_GPU]) + ")");

		if(gpu && baseline[V_LAG] <= GPU_BOUND_LAG_MS) {
			warnings.add("Baseline is CPU-bound: costs are hidden, emulate a slower GPU");
		}
		if(mc.gameSettings.enableVsync) {
			warnings.add("vsync was on");
		}
		if(mc.isFramerateLimitBelowMax()) {
			warnings.add("The FPS limit was " + mc.gameSettings.limitFramerate);
		}
		if(gpu && baseline[V_GPU] - allOff[V_GPU] < 0.03D * baseline[V_GPU]) {
			warnings.add("The mask did nothing: switch on Debug > Profiling in the pack");
		}
		if(gpu && Math.abs(drift) > 0.05D * baseline[V_GPU]) {
			warnings.add("The scene changed during the run, repeat it standing still");
		}

		for(String line : lines) chat(line);
		for(String warning : warnings) chat(EnumChatFormatting.RED + warning);
		writeLog(lines, warnings);
	}

	private String effectLine(String name, int state, double[] baseline) {
		double gpu = baseline[V_GPU] - stateMedian[state][V_GPU];
		double frame = baseline[V_FRAME] - stateMedian[state][V_FRAME];
		return name + ": GPU " + ms(gpu) + " ms, frame " + ms(frame) + " ms, " + percent(gpu, baseline[V_GPU]) + " of baseline GPU";
	}

	private static int stateMask(int state) {
		if(state == 0 || state == RUN_STATES - 1) return 0;
		if(state == RUN_STATES - 2) return ALL_MASK;
		return 1 << (state - 1);
	}

	private static String stateName(int state) {
		if(state == 0 || state == RUN_STATES - 1) return "baseline";
		if(state == RUN_STATES - 2) return "all off";
		return EFFECTS[state - 1];
	}

	private static double median(double[] values, int count) {
		Arrays.sort(values, 0, count);
		int middle = count / 2;
		return (count & 1) == 1 ? values[middle] : (values[middle - 1] + values[middle]) * 0.5D;
	}

	private static String percent(double delta, double base) {
		double value = base > 0.0D ? delta / base * 100.0D : 0.0D;
		return String.format(Locale.US, "%.1f", value) + "%";
	}

	private static void chat(String text) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.thePlayer != null) mc.thePlayer.addChatMessage(new ChatComponentText(text));
	}

	private static void writeLog(List<String> lines, List<String> warnings) {
		File folder = new File(MainRegistry.configHbmDir, "shaderpack");
		folder.mkdirs();
		File file = new File(folder, "profile.log");
		try(Writer writer = new OutputStreamWriter(new FileOutputStream(file, true), "UTF-8")) {
			for(String line : lines) writer.write(line + "\r\n");
			for(String warning : warnings) writer.write("WARNING: " + warning + "\r\n");
			writer.write("\r\n");
		} catch(IOException e) {
			MainRegistry.logger.error("Could not write " + file.getAbsolutePath(), e);
		}
	}

	private void ensureQueries() {
		if(queryIds != null) return;
		queryIds = GLContext.getCapabilities().OpenGL33 ? new int[SLOTS * MARKS] : new int[0];
		gpuTiming = queryIds.length > 0;
		for(int i = 0; i < queryIds.length; i++) {
			queryIds[i] = GL15.glGenQueries();
		}
	}

	private void issue(int slot, int mark) {
		if(!gpuTiming) return;
		issued[slot] |= 1 << mark;
		GL33.glQueryCounter(queryIds[queryIndex(slot, mark)], GL33.GL_TIMESTAMP);
	}

	private static int queryIndex(int slot, int mark) {
		return slot * MARKS + mark;
	}

	private static String switchedOff() {
		StringBuilder sb = new StringBuilder();
		for(int bit = 0; bit < EFFECTS.length; bit++) {
			if((ShaderPackParams.profileMask & (1 << bit)) == 0) continue;
			if(sb.length() > 0) sb.append(", ");
			sb.append(EFFECTS[bit]);
		}
		return sb.toString();
	}

	private static String ms(double value) {
		return String.format(Locale.US, "%.2f", value);
	}

	/** The eight values of one completed frame in milliseconds, plus the profile mask it was issued under. */
	private static final class FrameSample {

		public final double[] values;
		public final int mask;

		private FrameSample(double[] values, int mask) {
			this.values = values;
			this.mask = mask;
		}
	}
}
