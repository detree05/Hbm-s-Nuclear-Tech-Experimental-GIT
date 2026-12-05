package com.hbm.commands;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.saveddata.GroundLaserSavedData;
import com.hbm.saveddata.LagrangeLaserSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteConstellation;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CommandSatellites extends CommandBase {
	@Override
	public String getCommandName() {
		return "ntmsatellites";
	}

	@Override
	public String getCommandUsage(ICommandSender iCommandSender) {
		return "/" + getCommandName() + " <orbit|descend|list>";
	}

	private void showUsage(ICommandSender sender) {
		sendUsageLine(sender, "orbit", "Launch the held satellite.");
		sendUsageLine(sender, "descend <frequency>", "Deletes satellite by frequency.");
		sendUsageLine(sender, "list", "Lists all active satellites.");
	}

	private void sendUsageLine(ICommandSender sender, String usage, String description) {
		sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GREEN + "/" + getCommandName() + " " + usage + " " + EnumChatFormatting.LIGHT_PURPLE + "- " + description));
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		if(!(sender instanceof EntityPlayer)) {
			sender.addChatMessage(new ChatComponentTranslation("commands.satellite.should_be_run_as_player").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
			return;
		}
		if(args.length == 0) {
			showUsage(sender);
			return;
		}
		switch(args[0]) {
		case "orbit":
			EntityPlayer player = getCommandSenderAsPlayer(sender);
			ItemStack held = player.getHeldItem();
			if(held != null && held.getItem() instanceof ISatChip && held.getItem() != ModItems.sat_chip && held.getItem() != ModItems.sat_gerald) {
				if(held.getItem() == ModItems.orbital_station_module) {
					CelestialBody body = CelestialRegistry.getBody(player.worldObj);
					if(body == null || body.parent == null || SpaceConfig.inOrbit(player.worldObj)) {
						sender.addChatMessage(new ChatComponentTranslation("commands.satellite.cannot_orbit").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
						break;
					}
					OrbitalStation.create(body, held.hasDisplayName() ? held.getDisplayName() : "", ISatChip.getFreqS(held));
					held.stackSize -= 1;
					ChatComponentTranslation message = new ChatComponentTranslation("commands.satellite.station_created", new ChatComponentTranslation("body." + body.id));
					message.getChatStyle().setColor(EnumChatFormatting.GREEN);
					sender.addChatMessage(message);
					break;
				}
				if(!CelestialRegistry.canHoldSatellites(player.worldObj)) {
					sender.addChatMessage(new ChatComponentTranslation("commands.satellite.cannot_orbit").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
					break;
				}
				XSatelliteRegistry.orbit(player.worldObj, held, ISatChip.getFreqS(held), player.posX, player.posY, player.posZ);
				held.stackSize -= 1;
				sender.addChatMessage(new ChatComponentTranslation("commands.satellite.satellite_orbited").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN)));
			} else {
				sender.addChatMessage(new ChatComponentTranslation("commands.satellite.not_a_satellite").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
			}
			break;
		case "descend":
			int freq = parseInt(sender, args[1]);
			SatelliteSavedData data = SatelliteSavedData.getData(sender.getEntityWorld());
			if(data.sats.containsKey(freq)) {
				data.sats.remove(freq);
				data.markDirty();
				sender.addChatMessage(new ChatComponentTranslation("commands.satellite.satellite_descended").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN)));
			} else {
				sender.addChatMessage(new ChatComponentTranslation("commands.satellite.no_satellite").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
			}
			break;
		case "list":
			data = SatelliteSavedData.getData(sender.getEntityWorld());
			LagrangeLaserSavedData lasers = LagrangeLaserSavedData.get();
			GroundLaserSavedData groundLasers = GroundLaserSavedData.get();
			if(data.sats.isEmpty() && lasers.lasers().isEmpty() && groundLasers.stations().isEmpty()) {
				ChatComponentTranslation message = new ChatComponentTranslation("commands.satellite.no_active_satellites");
				message.getChatStyle().setColor(EnumChatFormatting.RED);
				sender.addChatMessage(message);
			} else {
				data.sats.forEach((listFreq, sat) -> {
					String messageText = String.valueOf(listFreq) + " - " + sat.getClass().getSimpleName();

					if(sat instanceof SatelliteConstellation) {
						SatelliteConstellation constellation = (SatelliteConstellation) sat;
						for(Map.Entry<String, SatelliteConstellation.BodyCounts> entry : constellation.getBodyCounts().entrySet()) {
							SatelliteConstellation.BodyCounts counts = entry.getValue();
							messageText += " [" + entry.getKey() + " - Data Relay: " + counts.dataRelayCount + ", KerboNet: " + counts.kerboNetCount + "]";
						}
					}

					ChatComponentText message = new ChatComponentText(messageText);
					message.getChatStyle().setColor(EnumChatFormatting.GREEN);
					sender.addChatMessage(message);
				});

				for(LagrangeLaserSavedData.Laser laser : lasers.lasers()) {
					String state = lasers.isReady(laser.frequency, laser.point) ? "ready" : Math.round(lasers.getProgress(laser.frequency, laser.point) * 100) + "%";

					// the body name is a lang key, translated on the client
					ChatComponentText message = new ChatComponentText(laser.frequency + " - Lagrange laser at ");
					message.appendSibling(new ChatComponentTranslation("body." + laser.point));
					message.appendText(": " + state);
					message.getChatStyle().setColor(EnumChatFormatting.GREEN);
					sender.addChatMessage(message);
				}

				for(GroundLaserSavedData.Station station : groundLasers.stations()) {
					String state = groundLasers.isRunning(station.frequency, station.body) ? "running" : "stopped";

					// the body name is a lang key, translated on the client
					ChatComponentText message = new ChatComponentText(station.frequency + " - Ground laser station on ");
					message.appendSibling(new ChatComponentTranslation("body." + station.body));
					message.appendText(": " + state);
					message.getChatStyle().setColor(EnumChatFormatting.GREEN);
					sender.addChatMessage(message);
				}
			}
			break;
		default:
			showUsage(sender);
			break;
		}
	}

	@SuppressWarnings("rawtypes")
	@Override
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(!(sender instanceof EntityPlayer)) {
			return Collections.emptyList();
		}
		if(args.length < 1) {
			return Collections.emptyList();
		}
		if(args.length == 1) {
			return getListOfStringsMatchingLastWord(args, "orbit", "descend", "list");
		}
		if(args[0].equals("descend")) {
			return getListOfStringsFromIterableMatchingLastWord(args, SatelliteSavedData.getData(sender.getEntityWorld()).sats.keySet().stream().map(String::valueOf).collect(Collectors.toList()));
		}
		return Collections.emptyList();
	}
}
