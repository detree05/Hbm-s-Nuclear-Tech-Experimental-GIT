package com.hbm.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

public class CommandStations extends CommandBase {

	@Override
	public String getCommandName() {
		return "ntmstations";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/" + getCommandName() + " <create|tp|list|leave|travel>";
	}

	private void showUsage(ICommandSender sender) {
		sendUsageLine(sender, "create [bodyId] [name]", "Creates a station around a body (default: current body) and teleports you to it.");
		sendUsageLine(sender, "tp <id|name>", "Teleport to a station.");
		sendUsageLine(sender, "list", "Lists all active stations.");
		sendUsageLine(sender, "leave", "Leave the station for the body it orbits.");
		sendUsageLine(sender, "travel <bodyId>", "Starts a transfer or FTL jump to the given body.");
	}

	private void sendUsageLine(ICommandSender sender, String usage, String description) {
		ChatComponentText message = new ChatComponentText(EnumChatFormatting.GREEN + "/" + getCommandName() + " " + usage + " " + EnumChatFormatting.LIGHT_PURPLE + "- " + description);
		sender.addChatMessage(message);
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 2;
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		if(!(sender instanceof EntityPlayer)) {
			showMessage(sender, "commands.satellite.should_be_run_as_player", true);
			return;
		} else if(args.length == 0) {
			showUsage(sender);
			return;
		}

		EntityPlayerMP player = getCommandSenderAsPlayer(sender);
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return;

		switch(args[0]) {
		case "create": {
			CelestialBody body = null;
			int nameStart = 1;

			if(args.length > 1) {
				body = CelestialRegistry.byId(args[1].toLowerCase(Locale.US));
				nameStart = 2;
				if(body == null) {
					showMessage(sender, "commands.station.invalid_body", true);
					return;
				}
			} else {
				body = CelestialRegistry.getBody(player.worldObj);
				if(body == null) body = CelestialRegistry.kerbin();
			}

			if(body.parent == null) {
				showMessage(sender, "commands.station.star_body", true);
				return;
			}

			String name = joinArgs(args, nameStart);

			OrbitalStation station = data.addStation(body);
			station.orbiting = station.target = body;
			station.setState(OrbitalStation.StationState.ORBIT, 0);
			station.hasStation = true;
			station.name = name;
			data.markDirty();

			ChatComponentTranslation message = new ChatComponentTranslation("commands.station.created", new ChatComponentTranslation("body." + body.id), getStationId(station));
			message.getChatStyle().setColor(EnumChatFormatting.GREEN);
			sender.addChatMessage(message);

			teleportToStation(player, station);
			break;
		}
		case "tp": {
			if(args.length < 2) {
				showMessage(sender, "commands.station.invalid_station", true);
				return;
			}

			OrbitalStation station = findStation(data, joinArgs(args, 1));
			if(station == null) {
				showMessage(sender, "commands.station.no_match", true);
				return;
			}

			teleportToStation(player, station);
			showMessage(sender, "commands.station.teleported", false);
			break;
		}
		case "list": {
			boolean hasAnyStations = false;
			for(OrbitalStation station : data.getStations().values()) {
				if(!station.hasStation) continue;

				String messageText = getStationId(station);
				if(!station.name.isEmpty()) messageText += " - " + station.name;
				messageText += " (" + station.orbiting.id + ")";

				ChatComponentText message = new ChatComponentText(messageText);
				message.getChatStyle().setColor(EnumChatFormatting.GREEN);
				sender.addChatMessage(message);

				hasAnyStations = true;
			}

			if(!hasAnyStations) {
				showMessage(sender, "commands.station.no_stations", true);
			}
			break;
		}
		case "leave": {
			if(!SpaceConfig.inOrbit(player.worldObj)) {
				showMessage(sender, "commands.station.not_on_station", true);
				return;
			}

			OrbitalStation station = data.getStationFromPosition((int) player.posX, (int) player.posZ);
			if(station == null) {
				showMessage(sender, "commands.station.not_on_station", true);
				return;
			}

			// Bodies without a dimension send you back to the overworld
			int dimensionId = station.getSurfaceDimension();
			WorldServer targetWorld = MinecraftServer.getServer().worldServerForDimension(dimensionId);
			if(targetWorld == null) return;

			ChunkCoordinates spawn = targetWorld.getSpawnPoint();

			player.mountEntity(null);
			OrbitTeleporter.teleport(player, dimensionId, spawn.posX + 0.5D, 300.0D, spawn.posZ + 0.5D, true);

			showMessage(sender, "commands.station.left", false);
			break;
		}
		case "travel": {
			if(args.length < 2) {
				showMessage(sender, "commands.station.invalid_body", true);
				return;
			}

			if(!SpaceConfig.inOrbit(player.worldObj)) {
				showMessage(sender, "commands.station.not_on_station", true);
				return;
			}

			OrbitalStation station = data.getStationFromPosition((int) player.posX, (int) player.posZ);
			if(station == null) {
				showMessage(sender, "commands.station.not_on_station", true);
				return;
			}

			CelestialBody body = CelestialRegistry.byId(args[1].toLowerCase(Locale.US));
			if(body == null) {
				showMessage(sender, "commands.station.invalid_body", true);
				return;
			}

			if(body.parent == null) {
				showMessage(sender, "commands.station.star_body", true);
				return;
			}

			OrbitalStation.TravelResult result = station.travelTo(player.worldObj, body);
			switch(result) {
			case SUCCESS_TRANSFER:
				showBodyMessage(sender, "commands.station.travel_transfer", body, false);
				break;
			case SUCCESS_FTL:
				showBodyMessage(sender, "commands.station.travel_ftl", body, false);
				break;
			case ALREADY_TRAVELLING:
				showMessage(sender, "commands.station.travel_busy", true);
				break;
			case ALREADY_ORBITING:
				showBodyMessage(sender, "commands.station.travel_already_orbiting", body, true);
				break;
			case CANNOT_TRAVEL:
			default:
				showMessage(sender, "commands.station.travel_cannot", true);
				break;
			}
			break;
		}
		default:
			showUsage(sender);
			return;
		}
	}

	private static void teleportToStation(EntityPlayerMP player, OrbitalStation station) {
		int x = station.dX * OrbitalStation.STATION_SIZE + (OrbitalStation.STATION_SIZE / 2);
		int z = station.dZ * OrbitalStation.STATION_SIZE + (OrbitalStation.STATION_SIZE / 2);

		WorldServer orbitWorld = DimensionManager.getWorld(SpaceConfig.orbitDimension);
		if(orbitWorld == null) {
			DimensionManager.initDimension(SpaceConfig.orbitDimension);
			orbitWorld = DimensionManager.getWorld(SpaceConfig.orbitDimension);
		}
		if(orbitWorld == null) return;

		OrbitalStation.spawn(orbitWorld, x, z);

		player.mountEntity(null);

		if(player.dimension != SpaceConfig.orbitDimension) {
			OrbitTeleporter.teleport(player, SpaceConfig.orbitDimension, x + 0.5D, 130.0D, z + 0.5D, false);
		} else {
			player.setPositionAndUpdate(x + 0.5D, 130.0D, z + 0.5D);
		}
	}

	private static String getStationId(OrbitalStation station) {
		return "0x" + Integer.toHexString(new ChunkCoordIntPair(station.dX, station.dZ).hashCode()).toUpperCase(Locale.US);
	}

	private static OrbitalStation findStation(OrbitalStationSavedData data, String toMatch) {
		for(OrbitalStation station : data.getStations().values()) {
			if(!station.hasStation) continue;

			if(station.name.trim().equalsIgnoreCase(toMatch) || getStationId(station).equalsIgnoreCase(toMatch)) {
				return station;
			}
		}

		return null;
	}

	private static String joinArgs(String[] args, int start) {
		StringBuilder builder = new StringBuilder();
		for(int i = start; i < args.length; i++) {
			if(builder.length() > 0) builder.append(' ');
			builder.append(args[i]);
		}
		return builder.toString().trim();
	}

	private static void showMessage(ICommandSender sender, String key, boolean isError) {
		ChatComponentTranslation message = new ChatComponentTranslation(key);
		message.getChatStyle().setColor(isError ? EnumChatFormatting.RED : EnumChatFormatting.GREEN);
		sender.addChatMessage(message);
	}

	private static void showBodyMessage(ICommandSender sender, String key, CelestialBody body, boolean isError) {
		ChatComponentTranslation message = new ChatComponentTranslation(key, new ChatComponentTranslation("body." + body.id));
		message.getChatStyle().setColor(isError ? EnumChatFormatting.RED : EnumChatFormatting.GREEN);
		sender.addChatMessage(message);
	}

	@SuppressWarnings("rawtypes")
	@Override
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(!(sender instanceof EntityPlayer)) {
			return Collections.emptyList();
		}
		if(args.length == 1) {
			return getListOfStringsMatchingLastWord(args, "create", "tp", "list", "leave", "travel");
		}
		if(args.length == 2 && (args[0].equals("create") || args[0].equals("travel"))) {
			List<String> ids = new ArrayList<String>();
			for(CelestialBody body : CelestialRegistry.all()) {
				if(body.parent != null) ids.add(body.id);
			}
			return getListOfStringsMatchingLastWord(args, ids.toArray(new String[0]));
		}
		if(args.length == 2 && args[0].equals("tp")) {
			OrbitalStationSavedData data = OrbitalStationSavedData.get();
			if(data == null) return Collections.emptyList();

			List<String> options = new ArrayList<String>();
			for(OrbitalStation station : data.getStations().values()) {
				if(!station.hasStation) continue;
				options.add(getStationId(station));
				if(!station.name.trim().isEmpty() && station.name.indexOf(' ') < 0) options.add(station.name);
			}
			return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
		}
		return Collections.emptyList();
	}

}
