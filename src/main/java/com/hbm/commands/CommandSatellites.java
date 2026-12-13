package com.hbm.commands;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.saveddata.GroundLaserSavedData;
import com.hbm.saveddata.LagrangeLaserSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.StarRingsSavedData;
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
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class CommandSatellites extends CommandBase {
	@Override
	public String getCommandName() {
		return "ntmsatellites";
	}

	@Override
	public String getCommandUsage(ICommandSender iCommandSender) {
		return "/" + getCommandName() + " <orbit|descend|list|star>";
	}

	private void showUsage(ICommandSender sender) {
		sendUsageLine(sender, "orbit", "Launch the held satellite.");
		sendUsageLine(sender, "descend <frequency>", "Deletes satellite by frequency.");
		sendUsageLine(sender, "list", "Lists all active satellites.");
		sendUsageLine(sender, "star light <frequency>", "Debug: lights an artificial sun.");
		sendUsageLine(sender, "star sections <frequency> <0-36> [artificial]", "Debug: sets the ring sections of Kerbol or an artificial sun.");
		sendUsageLine(sender, "star fuel <0|1> <fluid> <mB> [frequency]", "Debug: fills a Kerbol or artificial sun fuel tank.");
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
			StarRingsSavedData starRings = StarRingsSavedData.get();
			Map<String, StarRingsSavedData.Star> stars = starRings.snapshot();
			if(data.sats.isEmpty() && lasers.lasers().isEmpty() && groundLasers.stations().isEmpty() && stars.isEmpty()) {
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

				for(Map.Entry<String, StarRingsSavedData.Star> entry : stars.entrySet()) {
					StarRingsSavedData.Star star = entry.getValue();
					String name = StarRingsSavedData.KERBOL.equals(entry.getKey()) ? "Kerbol"
						: StarRingsSavedData.isArtificial(entry.getKey()) ? "Artificial Sun " + star.frequency : entry.getKey();
					String messageText = star.frequency + " - " + name + " rings: " + star.sections + "/" + StarRingsSavedData.SECTIONS
						+ ", fuel " + star.fuel[0].getName() + " " + star.fill[0] + " mB + " + star.fuel[1].getName() + " " + star.fill[1] + " mB, "
						+ starRings.getPower(entry.getKey()) + " TU/t";

					ChatComponentText message = new ChatComponentText(messageText);
					message.getChatStyle().setColor(EnumChatFormatting.GREEN);
					sender.addChatMessage(message);
				}
			}
			break;
		case "star":
			handleStar(sender, args);
			break;
		default:
			showUsage(sender);
			break;
		}
	}

	private void handleStar(ICommandSender sender, String[] args) {
		if(args.length < 2) {
			showUsage(sender);
			return;
		}

		StarRingsSavedData data = StarRingsSavedData.get();

		if("light".equals(args[1])) {
			if(args.length < 3) {
				showUsage(sender);
				return;
			}
			int freq = parseInt(sender, args[2]);

			if(!data.light(freq)) {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Frequency " + freq + " already has a star"));
			} else {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GREEN + "Artificial Sun " + freq + " lit"));
			}
			return;
		}

		if("sections".equals(args[1])) {
			if(args.length < 4) {
				showUsage(sender);
				return;
			}
			int freq = parseInt(sender, args[2]);
			int sections = parseInt(sender, args[3]);

			boolean artificial = args.length >= 5 && "artificial".equalsIgnoreCase(args[4]);
			String key = artificial ? StarRingsSavedData.artificialKey(freq) : StarRingsSavedData.KERBOL;
			String name = artificial ? "Artificial Sun " + freq : "Kerbol";

			data.debugSetSections(key, freq, sections);
			StarRingsSavedData.Star star = data.get(key);
			sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GREEN + name + " rings set to " + (star == null ? 0 : star.sections) + "/" + StarRingsSavedData.SECTIONS + " at frequency " + freq));
			return;
		}

		if("fuel".equals(args[1])) {
			if(args.length < 5) {
				showUsage(sender);
				return;
			}
			int tank = parseInt(sender, args[2]);
			int amount = parseInt(sender, args[4]);
			if(tank != 0 && tank != 1) {
				showUsage(sender);
				return;
			}

			String key = StarRingsSavedData.KERBOL;
			String name = "Kerbol";

			if(args.length >= 6) {
				int freq = parseInt(sender, args[5]);
				key = StarRingsSavedData.artificialKey(freq);
				name = "Artificial Sun " + freq;
			}

			if(data.get(key) == null) {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "No star yet, set sections first."));
				return;
			}
			FluidType type = Fluids.fromName(args[3].toUpperCase(Locale.ROOT));
			if(type == Fluids.NONE && !"none".equalsIgnoreCase(args[3])) {
				sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Unknown fluid: " + args[3]));
				return;
			}
			data.debugSetFuel(key, tank, type, amount);
			StarRingsSavedData.Star star = data.get(key);
			sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GREEN + name + " fuel " + tank + ": " + star.fuel[tank].getName() + " " + star.fill[tank] + " mB"));
			return;
		}

		showUsage(sender);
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
			return getListOfStringsMatchingLastWord(args, "orbit", "descend", "list", "star");
		}
		if(args[0].equals("descend")) {
			return getListOfStringsFromIterableMatchingLastWord(args, SatelliteSavedData.getData(sender.getEntityWorld()).sats.keySet().stream().map(String::valueOf).collect(Collectors.toList()));
		}
		return Collections.emptyList();
	}
}
