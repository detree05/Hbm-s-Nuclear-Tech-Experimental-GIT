package com.hbm.commands;

import java.util.Collections;
import java.util.List;

import com.hbm.config.GeneralConfig;
import com.hbm.render.shader.ShaderPackCompat;
import com.hbm.render.shader.ShaderPackProfiler;

import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;

/**
 * Toggles the shader pack profiler overlay and runs the A/B measurement of the pack effects.
 * Developer tool, registered only in debug mode.
 */
public class CommandShaderProfile extends CommandBase {

	public static void register() {
		if(FMLLaunchHandler.side() != Side.CLIENT || !GeneralConfig.enableDebugMode) return;
		ClientCommandHandler.instance.registerCommand(new CommandShaderProfile());
	}

	@Override
	public String getCommandName() {
		return "ntmshaderprofile";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/ntmshaderprofile [run [frames] | stop]";
	}

	@Override
	public boolean canCommandSenderUseCommand(ICommandSender sender) {
		return true;
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		ShaderPackProfiler profiler = ShaderPackProfiler.INSTANCE;

		if(args.length == 0) {
			profiler.overlay = !profiler.overlay;
			sender.addChatMessage(new ChatComponentText("NTM profiler overlay " + (profiler.overlay ? "on" : "off") + "."));
			return;
		}

		if("stop".equals(args[0])) {
			profiler.stopRun();
			sender.addChatMessage(new ChatComponentText("NTM profiler run stopped."));
			return;
		}

		if("run".equals(args[0])) {
			if(!ShaderPackCompat.isShaderPackInUse()) {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "No shader pack is in use."));
				return;
			}
			if(profiler.isRunActive()) {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "An NTM profiler run is already going."));
				return;
			}

			int frames = 120;
			if(args.length > 1) {
				try {
					frames = Integer.parseInt(args[1]);
				} catch(NumberFormatException e) {
					sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Frames must be a number."));
					return;
				}
			}
			frames = Math.max(30, Math.min(2000, frames));
			profiler.startRun(frames);
			return;
		}

		sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + getCommandUsage(sender)));
	}

	@SuppressWarnings("rawtypes")
	@Override
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(args.length == 1) return getListOfStringsMatchingLastWord(args, "run", "stop");
		return Collections.emptyList();
	}
}
