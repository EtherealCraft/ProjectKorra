package com.projectkorra.projectkorra.ability.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.projectkorra.projectkorra.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

import com.projectkorra.projectkorra.BendingPlayer;
import com.projectkorra.projectkorra.Element;
import com.projectkorra.projectkorra.Element.SubElement;
import com.projectkorra.projectkorra.ProjectKorra;
import com.projectkorra.projectkorra.ability.AirAbility;
import com.projectkorra.projectkorra.ability.CoreAbility;
import com.projectkorra.projectkorra.ability.PassiveAbility;
import com.projectkorra.projectkorra.util.ChatUtil;
import com.projectkorra.projectkorra.util.ParticleEffect;

public class PassiveManager {

	private static final String LOOK_DOWN_MESSAGE_KEY = "projectkorra:look_down_message";

	private static final Map<String, CoreAbility> PASSIVES = new HashMap<>();
	private static final Map<PassiveAbility, Class<? extends CoreAbility>> PASSIVE_CLASSES = new HashMap<>();

	public static void registerPassives(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}
		for (final CoreAbility ability : PASSIVES.values()) {
			if (ability instanceof PassiveAbility) {
				if (!hasPassive(player, ability)) {
					continue;
				} else if (CoreAbility.hasAbility(player, ability.getClass())) {
					continue;
					/*
					 * Passive's such as not taking fall damage are managed in
					 * PKListener, so we do not want to create instances of them
					 * here. This just enables the passive to be displayed in /b
					 * d [element]passive
					 */
				}

				if (!((PassiveAbility) ability).isInstantiable()) {
					continue;
				}

				try {
					final Class<? extends CoreAbility> clazz = PASSIVE_CLASSES.get(ability);
					final Constructor<?> constructor = clazz.getConstructor(Player.class);
					final Object object = constructor.newInstance(player);
					((CoreAbility) object).start();
				} catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException | NoSuchMethodException | SecurityException e) {
					e.printStackTrace();
				}
			}
		}
	}

	/**
	 * Checks whether a player is allowed to use a fall-damage-negating passive
	 * (GracefulDescent, DensityShift, Acrobatics, and addon passives that opt in)
	 * based on where they are looking. When
	 * Properties.FallDamagePassives.RequireLookingDown is enabled, the player's
	 * pitch must be at least Properties.FallDamagePassives.MinimumPitch degrees
	 * (90 = straight down).
	 */
	public static boolean canSoftenFall(final Player player) {
		if (!ConfigManager.getConfig().getBoolean("Properties.FallDamagePassives.RequireLookingDown")) {
			return true;
		}
		return player.getLocation().getPitch() >= ConfigManager.getConfig().getDouble("Properties.FallDamagePassives.MinimumPitch");
	}

	/**
	 * Tells a player that they took fall damage because they weren't looking down.
	 * The text is Extras.FallDamagePassives.LookDownMessage in language.yml.
	 * <p>
	 * The time is stored on the player so that players with several elements only get
	 * one message per landing. FireJetPlus' FireCushion uses the same metadata key.
	 */
	public static void sendLookDownMessage(final Player player) {
		final long now = System.currentTimeMillis();
		if (player.hasMetadata(LOOK_DOWN_MESSAGE_KEY) && now - player.getMetadata(LOOK_DOWN_MESSAGE_KEY).get(0).asLong() < 500) {
			return;
		}

		final String message = ConfigManager.languageConfig.get().getString("Extras.FallDamagePassives.LookDownMessage");
		if (message != null && !message.isEmpty()) {
			player.setMetadata(LOOK_DOWN_MESSAGE_KEY, new FixedMetadataValue(ProjectKorra.plugin, now));
			player.sendMessage(ChatUtil.color(message));
		}
	}

	/**
	 * Plays a small poof of particles at the player's feet, matching the element
	 * that softened their landing.
	 */
	public static void playSoftLandingParticles(final Player player, final Element element) {
		final Location feet = player.getLocation().add(0, 0.15, 0);

		if (element == Element.AIR) {
			AirAbility.playAirbendingParticles(feet, 20, 0.4, 0.1, 0.4);
		} else if (element == Element.EARTH) {
			final Block ground = player.getLocation().subtract(0, 0.1, 0).getBlock();
			ParticleEffect.BLOCK_CRACK.display(feet, 30, 0.4, 0.1, 0.4, 0.1, ground.getType().isAir() ? Material.DIRT.createBlockData() : ground.getBlockData());
		} else if (element == Element.CHI) {
			ParticleEffect.CRIT.display(feet, 20, 0.3, 0.1, 0.3, 0.2);
		}
	}

	public static boolean hasPassive(final Player player, final CoreAbility passive) {
		if (player == null) {
			return false;
		} else if (passive == null) {
			return false;
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		Element element = passive.getElement();
		if (passive.getElement() instanceof SubElement) {
			element = ((SubElement) passive.getElement()).getParentElement();
		}
		if (bPlayer == null) {
			return false;
		} else if (!(passive instanceof PassiveAbility)) {
			return false;
		} else if (!passive.isEnabled()) {
			return false;
		} else if (!bPlayer.canBendPassive(passive)) {
			return false;
		} else if (!bPlayer.isToggled() && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")) {
			return false;
		} else if (!bPlayer.isElementToggled(element)) {
			return false;
		} else if (!bPlayer.isPassiveToggled(element)) {
			return false;
		} else if (!bPlayer.isToggledPassives()) {
			return false;
		}
		return true;
	}

	public static Set<String> getPassivesForElement(final Element element) {
		final Set<String> passives = new HashSet<>();
		for (final CoreAbility passive : PASSIVES.values()) {
			if (passive.getElement() == element) {
				passives.add(passive.getName());
			} else if (passive.getElement() instanceof SubElement) {
				final Element check = ((SubElement) passive.getElement()).getParentElement();
				if (check == element) {
					passives.add(passive.getName());
				}
			}
		}
		return passives;
	}

	public static Map<String, CoreAbility> getPassives() {
		return PASSIVES;
	}

	public static Map<PassiveAbility, Class<? extends CoreAbility>> getPassiveClasses() {
		return PASSIVE_CLASSES;
	}

}
