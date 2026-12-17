package net.slimeclient.bot;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.impl.PvpBotModule;

import java.util.UUID;

/**
 * A dummy to practise PvP on. It only exists in your own game, so nothing is sent to the server: your hits are worked out
 * here with the rules of a real player (attack cooldown, crits, sprint knockback, the half second of hit immunity, armor),
 * and it shows them like one, with the hurt flash, sounds, knockback, totem pops and dying. It walks and raises its shield when the module says so.
 */
public final class PracticeBot extends RemotePlayer {
    private static final int NO_DAMAGE_TICKS = 20, RESPAWN_TICKS = 50, RETURN_TICKS = 60, SHIELD_READY = 5, SHIELD_BROKEN = 100, REGEN_AFTER = 80, REGEN_EVERY = 50, TOTEM_REGEN = 900, TOTEM_REGEN_EVERY = 25;

    private final PvpBotModule module;
    private Vec3 home;
    private int immune, sinceHit, deadFor, totemRegen, totems, shieldOff, raised, swingIn;
    private float lastHit;
    private String gear = "";
    private boolean walking;

    public PracticeBot(ClientLevel level, PvpBotModule module) {
        super(level, new GameProfile(UUID.randomUUID(), "PvP Bot"));
        this.module = module;
        setId(-7310);
        totems = module.totemsLeft();
    }

    /** Your own entry in the player list: your skin, and your cape. */
    @Override
    protected PlayerInfo getPlayerInfo() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
    }

    /** Your skin as you see it, with what you changed it to in the client. */
    @Override
    public net.minecraft.world.entity.player.PlayerSkin getSkin() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? super.getSkin() : mc.player.getSkin();
    }

    public boolean isModelPartShown(PlayerModelPart part) {
        Player you = Minecraft.getInstance().player;
        return you == null || you.isModelPartShown(part);
    }

    // nothing but this game moves it
    @Override
    protected boolean isLocalClientAuthoritative() {
        return true;
    }

    // it borrows your list entry, but not your game mode
    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public Component getDisplayName() {
        if (!module.showHealth.on()) return Component.literal("PvP Bot");
        float hp = getHealth() + getAbsorptionAmount();
        String text = String.format(java.util.Locale.ROOT, "PvP Bot  §c%.1f ❤", hp);
        return Component.literal(module.totems.on() ? text + "  §e" + totems + " Totem" + (totems == 1 ? "" : "s") : text);
    }

    public int totems() {
        return totems;
    }

    /** Puts it at this spot, standing on free ground, looking along {@code yaw}. */
    public void place(Vec3 at, float yaw) {
        setPos(at.x, at.y, at.z);
        for (int up = 0; up < 6 && !level().noCollision(this, getBoundingBox()); up++) setPos(at.x, at.y + up + 1, at.z);
        home = position();
        xo = getX();
        yo = getY();
        zo = getZ();
        setYRot(yaw);
        setYHeadRot(yaw);
        yBodyRot = yaw;
        setDeltaMovement(Vec3.ZERO);
    }

    private void sound(SoundEvent event) {
        level().playLocalSound(getX(), getY(), getZ(), event, SoundSource.PLAYERS, 1, 1, false);
    }

    @Override
    public void tick() {
        // moved before the rest of the tick, which works out the walking animation from this movement
        if (home != null && !isDeadOrDying()) {
            steer();
            fall();
        }
        super.tick();
        if (home == null) return;
        var max = getAttribute(Attributes.MAX_HEALTH);
        if (max != null && max.getBaseValue() != module.health.get()) {
            max.setBaseValue(module.health.get());
            if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
        }
        wear();
        shield();
        if (isDeadOrDying()) {
            if (module.respawn.on() && ++deadFor >= RESPAWN_TICKS) revive();
            return;
        }
        sinceHit++;
        if (immune > 0) immune--;
        heal();
        idle();
    }

    private static float towards(float from, float to, float most) {
        float gap = net.minecraft.util.Mth.wrapDegrees(to - from);
        return from + Math.max(-most, Math.min(most, gap));
    }

    private float yawTo(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(z - getZ(), x - getX())) - 90;
    }

    /** Where it wants to go, and the jump over a block in its way. Only where the Movement setting says so, and never while knocked back. */
    private void steer() {
        walking = false;
        Player you = Minecraft.getInstance().player;
        if (you == null) return;
        boolean toYou = module.movement.is("Walks To You"), back = module.movement.is("Back To Its Spot") && sinceHit >= RETURN_TICKS;
        if (!toYou && !back) return;
        double x = toYou ? you.getX() : home.x, z = toYou ? you.getZ() : home.z, dx = x - getX(), dz = z - getZ();
        double far = Math.sqrt(dx * dx + dz * dz);
        if (far <= (toYou ? 2.6 : 0.35) || (toYou && hurtTime > 0)) return;
        walking = true;
        float yaw = towards(getYRot(), yawTo(x, z), 18);
        setYRot(yaw);
        setYHeadRot(yaw);
        if (horizontalCollision && onGround()) jumpFromGround();
    }

    /** The game's own movement, the one you have too, so walking, falling, stepping up and being knocked back are a player's. */
    private void fall() {
        travel(walking ? new Vec3(0, 0, 1) : Vec3.ZERO);
        // the landing that stops the fall only happens for you in a client, and a knockback starts from this speed
        Vec3 v = getDeltaMovement();
        if (onGround() && v.y < -0.0784) setDeltaMovement(v.x, -0.0784, v.z);
        if (getY() < level().getMinY() - 8) {
            setPos(home.x, home.y, home.z);
            setDeltaMovement(Vec3.ZERO);
        }
    }

    /** The shield in the off hand is held up, facing you, until an axe knocks it down for a few seconds. */
    private void shield() {
        if (shieldOff > 0) shieldOff--;
        boolean want = module.raiseShield.on() && shieldOff == 0 && !isDeadOrDying();
        if (want && !isUsingItem()) {
            startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
            setLivingEntityFlag(1, true);
            setLivingEntityFlag(2, true);
            raised = 0;
        } else if (!want && isUsingItem()) {
            setLivingEntityFlag(1, false);
            stopUsingItem();
        }
        if (isUsingItem()) raised++;
    }

    public boolean shieldUp() {
        return isUsingItem() && raised >= SHIELD_READY;
    }

    /** A player is never quite still: the head follows you and looks around, and the arm swings when you come close. */
    private void idle() {
        Player you = Minecraft.getInstance().player;
        if (you == null) return;
        double dx = you.getX() - getX(), dz = you.getZ() - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        if (module.lookAt.on() || isUsingItem()) {
            float yaw = towards(getYRot(), yawTo(you.getX(), you.getZ()), 14);
            setYRot(yaw);
            setYHeadRot(yaw);
            yBodyRot = towards(yBodyRot, yaw, 14);
        }
        if (!module.animated.on()) return;
        float sway = (float) Math.sin(tickCount * 0.05) * 14;
        float look = flat < 18 ? yawTo(you.getX(), you.getZ()) : getYRot() + sway * 2;
        setYHeadRot(towards(getYHeadRot(), look + sway * 0.4f, 9));
        float pitch = flat < 18 ? (float) -Math.toDegrees(Math.atan2(you.getEyeY() - getEyeY(), Math.max(0.5, flat))) : (float) Math.sin(tickCount * 0.03) * 6;
        setXRot(towards(getXRot(), pitch, 6));
        if (flat < 3.6 && !isUsingItem() && --swingIn <= 0) {
            swing(net.minecraft.world.InteractionHand.MAIN_HAND, getMainHandItem().getAttackAnimation(), false);
            swingIn = 10 + getRandom().nextInt(14);
        }
    }

    private void heal() {
        if (totemRegen > 0) {
            totemRegen--;
            if (totemRegen % TOTEM_REGEN_EVERY == 0) setHealth(Math.min(getMaxHealth(), getHealth() + 1));
        } else if (module.regen.on() && sinceHit >= REGEN_AFTER && sinceHit % REGEN_EVERY == 0) {
            setHealth(Math.min(getMaxHealth(), getHealth() + 1));
        }
    }

    private void revive() {
        deadFor = 0;
        deathTime = 0;
        hurtTime = 0;
        immune = 0;
        totemRegen = 0;
        sinceHit = 0;
        shieldOff = 0;
        setAbsorptionAmount(0);
        setHealth(getMaxHealth());
        totems = module.totemsLeft();
        setPos(home.x, home.y, home.z);
        setDeltaMovement(Vec3.ZERO);
    }

    /** The picked gear. A refill of the totem count waits for the next death, unless the setting changed. */
    private void wear() {
        String key = module.armor.get() + "|" + module.held.get() + "|" + module.totems.on() + "|" + module.totemCount.get() + "|" + module.raiseShield.on();
        boolean changed = !key.equals(gear);
        if (changed) totems = module.totemsLeft();
        gear = key;
        ItemStack offhand = module.raiseShield.on() ? new ItemStack(Items.SHIELD) : totems > 0 ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY;
        if (changed || !ItemStack.isSameItem(getItemBySlot(EquipmentSlot.OFFHAND), offhand)) setItemSlot(EquipmentSlot.OFFHAND, offhand);
        if (!changed) return;
        Item[] set = switch (module.armor.get()) {
            case "Leather" -> new Item[]{Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
            case "Gold" -> new Item[]{Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS};
            case "Chainmail" -> new Item[]{Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS};
            case "Iron" -> new Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
            case "Diamond" -> new Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
            case "Netherite" -> new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
            default -> null;
        };
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < slots.length; i++) setItemSlot(slots[i], set == null ? ItemStack.EMPTY : new ItemStack(set[i]));
        Item hand = switch (module.held.get()) {
            case "Diamond Sword" -> Items.DIAMOND_SWORD;
            case "Netherite Sword" -> Items.NETHERITE_SWORD;
            case "Netherite Axe" -> Items.NETHERITE_AXE;
            default -> null;
        };
        setItemSlot(EquipmentSlot.MAINHAND, hand == null ? ItemStack.EMPTY : new ItemStack(hand));
    }

    /** What is left of {@code damage} after armor and Protection. */
    private float absorbed(float damage) {
        float points, toughness;
        switch (module.armor.get()) {
            case "Leather" -> { points = 7; toughness = 0; }
            case "Gold" -> { points = 11; toughness = 0; }
            case "Chainmail" -> { points = 12; toughness = 0; }
            case "Iron" -> { points = 15; toughness = 0; }
            case "Diamond" -> { points = 20; toughness = 8; }
            case "Netherite" -> { points = 20; toughness = 12; }
            default -> { points = 0; toughness = 0; }
        }
        float armor = Math.max(points * 0.2f, Math.min(20, points - damage / (2 + toughness / 4)));
        float left = damage * (1 - armor / 25);
        return left * (1 - Math.min(20, module.protection.f() * 4) / 25);
    }

    /** The damage of what you hold. The game does not tell the client about it, so it is read off the item. */
    private static float weapon(Player you) {
        ItemStack stack = you.getMainHandItem();
        double[] damage = {you.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE)) damage[0] += modifier.amount();
        });
        for (var e : stack.getEnchantments().entrySet())
            if (e.getKey().is(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS)) damage[0] += 0.5 + 0.5 * e.getIntValue();
        return (float) damage[0];
    }

    /** You hit it: the same steps as hitting a real player. */
    public void hit(Player you) {
        if (isDeadOrDying()) return;
        float strength = you.getAttackStrengthScale(0.5f);
        you.resetAttackStrengthTicker();
        if (blocked(you)) return;
        float raw = weapon(you) * (0.2f + strength * strength * 0.8f);
        boolean strong = strength > 0.9f, sprint = strong && you.isSprinting();
        boolean crit = strong && you.fallDistance > 0 && !you.onGround() && !you.onClimbable() && !you.isInWater() && !you.isPassenger() && !you.isSprinting();
        if (crit) raw *= 1.5f;
        // for half a second after a hit only a harder hit counts, and only by how much harder it is
        boolean fresh = immune <= NO_DAMAGE_TICKS / 2;
        if (!fresh && raw <= lastHit) {
            sound(SoundEvents.PLAYER_ATTACK_NODAMAGE);
            return;
        }
        float dealt = absorbed(fresh ? raw : raw - lastHit);
        lastHit = raw;
        sinceHit = 0;
        sound(crit ? SoundEvents.PLAYER_ATTACK_CRIT : sprint ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : strong ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK);
        if (crit) Minecraft.getInstance().particleEngine.createTrackingEmitter(this, ParticleTypes.CRIT);
        if (fresh) {
            immune = NO_DAMAGE_TICKS;
            animateHurt(you.getYRot());
            hurtTime = 10;
            hurtDuration = 10;
            sound(SoundEvents.PLAYER_HURT);
            push(you, sprint);
        }
        take(dealt);
    }

    /** A raised shield stops hits from the front. An axe knocks it down instead. */
    private boolean blocked(Player you) {
        if (!shieldUp()) return false;
        double yaw = Math.toRadians(getYRot()), dx = you.getX() - getX(), dz = you.getZ() - getZ();
        if (-Math.sin(yaw) * dx + Math.cos(yaw) * dz <= 0) return false;
        sinceHit = 0;
        if (you.getMainHandItem().is(net.minecraft.tags.ItemTags.AXES)) {
            shieldOff = SHIELD_BROKEN;
            sound(SoundEvents.SHIELD_BREAK.value());
        } else {
            sound(SoundEvents.SHIELD_BLOCK.value());
        }
        // a shield also throws the attacker back, here only where nothing but your own game is watching
        if (Minecraft.getInstance().hasSingleplayerServer()) impulse(you, 0.5, getX() - you.getX(), getZ() - you.getZ());
        return true;
    }

    /** What the game does to anything that gets knocked back: half of the old speed stays, and it only goes up from the ground. */
    private static void impulse(LivingEntity who, double strength, double x, double z) {
        double length = Math.sqrt(x * x + z * z);
        if (strength <= 0 || length < 1.0E-5) return;
        Vec3 v = who.getDeltaMovement();
        who.setDeltaMovement(v.x / 2 - x / length * strength, who.onGround() ? Math.min(0.4, v.y / 2 + strength) : v.y, v.z / 2 - z / length * strength);
    }

    /** The two knockbacks of a player's hit, in the game's order: away from you, then along your view for sprinting and the Knockback enchantment. */
    private void push(Player you, boolean sprint) {
        double power = module.knockback.get() * (module.armor.is("Netherite") ? 0.6 : 1);
        impulse(this, 0.4 * power, you.getX() - getX(), you.getZ() - getZ());
        double extra = (sprint ? 1 : 0) + enchant(you);
        if (extra > 0) {
            double yaw = Math.toRadians(you.getYRot());
            impulse(this, extra * 0.5 * power, Math.sin(yaw), -Math.cos(yaw));
            you.setDeltaMovement(you.getDeltaMovement().multiply(0.6, 1, 0.6));
            you.setSprinting(false);
        }
    }

    private static int enchant(Player you) {
        for (var e : you.getMainHandItem().getEnchantments().entrySet())
            if (e.getKey().is(net.minecraft.world.item.enchantment.Enchantments.KNOCKBACK)) return e.getIntValue();
        return 0;
    }

    private void take(float damage) {
        float shield = getAbsorptionAmount(), left = Math.max(0, damage - shield);
        setAbsorptionAmount(Math.max(0, shield - damage));
        float health = getHealth() - left;
        if (health > 0) {
            setHealth(health);
        } else if (totems > 0) {
            pop();
        } else {
            setHealth(0);
            deadFor = 0;
            sound(SoundEvents.PLAYER_DEATH);
        }
    }

    /** What a Totem of Undying does: one health, four golden hearts, and strong healing for a while. */
    private void pop() {
        totems--;
        setHealth(1);
        setAbsorptionAmount(8);
        totemRegen = TOTEM_REGEN;
        sound(SoundEvents.TOTEM_USE);
        Minecraft.getInstance().particleEngine.createTrackingEmitter(this, ParticleTypes.TOTEM_OF_UNDYING, 30);
    }
}
