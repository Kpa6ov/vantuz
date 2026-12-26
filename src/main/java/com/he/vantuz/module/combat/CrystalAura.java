package com.he.vantuz.module.combat;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ModeSetting;
import com.he.vantuz.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.world.World;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.explosion.ExplosionImpl;

public final class CrystalAura extends Module {
    private final BoolSetting autoAnchor = add(new BoolSetting("AutoAnchor", false));
    private final AnchorSequence sequence = new AnchorSequence();
    private BlockPos anchor;
    private ClientPlayerEntity anchorPlayer;
    private int anchorSlot;

    private final BoolSetting semi = add(new TraceSwitch("Semi", false, false, "Semi off"));
    private final ArrayList<ManualCrystal> pending = new ArrayList<>();
    private ClientPlayerEntity pendingPlayer;

    private SemiDiagnostics trace;
    private java.lang.ref.WeakReference<ClientPlayerEntity> tracePlayer;
    private long traceScope, placementSerial;

    private final class TraceSwitch extends BoolSetting {
        private final boolean closeValue;
        private final String reason;
        TraceSwitch(String name, boolean initial, boolean closeValue, String reason) {
            super(name, initial); this.closeValue = closeValue; this.reason = reason;
        }
        private void changed() { if (trace != null && get() == closeValue) closeTrace(reason); }
        @Override public void set(Boolean v) { super.set(v); changed(); }
        @Override public void toggle() { super.toggle(); changed(); }
        @Override public void fromJson(com.google.gson.JsonElement v) { super.fromJson(v); changed(); }
    }

    private void closeTrace(String why) {
        if (trace != null) trace.close(why);
        trace = null;
        tracePlayer = null;
    }

    private void syncTrace(ClientPlayerEntity player) {
        if (trace != null && (!diagnostics.get() || !semi.get() || manual.get() || !detonate.get()
                || tracePlayer.get() != player)) {
            closeTrace(!diagnostics.get() ? "Diagnostics off" : !semi.get() ? "Semi off"
                    : manual.get() ? "Manual on" : !detonate.get() ? "Break off" : "player changed");
        }
    }

    // Installed lazily once; the listener never captures a module, player or world.
    private static boolean stopRegistered;
    private static synchronized void installTraceStop() {
        if (stopRegistered) return;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            var modules = VantuzClient.MODULES;
            var current = modules == null ? null : modules.get(CrystalAura.class);
            if (current != null) current.closeTrace("client stopping");
        });
        stopRegistered = true;
    }

    private void startTrace(ClientPlayerEntity player) {
        if (trace == null) {
            installTraceStop();
            tracePlayer = new java.lang.ref.WeakReference<>(player);
            trace = new SemiDiagnostics(++traceScope, () -> ++placementSerial, System::nanoTime,
                    line -> VantuzClient.LOGGER.info("[crys] semi {}", line));
        }
    }

    private SemiDiagnostics.Seen sampleCrystal(Object original, int id, long packed) {
        BlockPos pos = BlockPos.fromLong(packed);
        if (!world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
            return SemiDiagnostics.Seen.UNLOADED;
        var atId = world.getEntityById(id);
        if (original instanceof EndCrystalEntity observed) {
            var reason = observed.getRemovalReason();
            if (reason == net.minecraft.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK
                    || reason == net.minecraft.entity.Entity.RemovalReason.CHANGED_DIMENSION
                    || reason == net.minecraft.entity.Entity.RemovalReason.UNLOADED_WITH_PLAYER)
                return SemiDiagnostics.Seen.UNLOADED;
            if (atId == observed && !observed.isRemoved()) return SemiDiagnostics.Seen.SAME;
        } else {
            // A live object cannot be the original once its weak reference has cleared.
            return atId == null ? SemiDiagnostics.Seen.UNKNOWN : SemiDiagnostics.Seen.REUSED;
        }
        if (atId != null && atId != original) return SemiDiagnostics.Seen.REUSED;
        var center = Vec3d.ofBottomCenter(pos);
        var replacements = world.getEntitiesByClass(EndCrystalEntity.class, new Box(pos),
                c -> c != original && c.isAlive() && !c.isRemoved() && c.squaredDistanceTo(center) <= 0.0001);
        return !replacements.isEmpty() ? SemiDiagnostics.Seen.REPLACED : SemiDiagnostics.Seen.REMOVED;
    }

    private static final int SEMI_SPAWN_TICKS = 20;
    private static final int SEMI_TRACK_TICKS = 40;
    private record ManualCrystal(BlockPos pos, int tick, EndCrystalEntity crystal) {}

    private final BoolSetting manual = add(new TraceSwitch("Manual", false, true, "Manual on"));
    private final BoolSetting marker = add(new BoolSetting("Marker", true));
    private final BoolSetting place = add(new BoolSetting("Place", true));
    private final BoolSetting detonate = add(new TraceSwitch("Break", true, false, "Break off"));
    private final BoolSetting hostileOnly = add(new BoolSetting("HostileOnly", true));
    private final ModeSetting priority = add(new ModeSetting("Priority", "Nearest", "Nearest", "Health", "Crosshair"));
    private final NumberSetting targetRange = add(new NumberSetting("TargetRange", 7, 1, 12, 0.5));
    private final NumberSetting fov = add(new NumberSetting("FOV", 360, 10, 360, 5));
    private final BoolSetting visibleOnly = add(new BoolSetting("VisibleOnly", true));
    private final ModeSetting placePriority = add(new ModeSetting("PlacePriority", "Balanced", "Balanced", "Closest", "Damage"));
    private final NumberSetting targetDistance = add(new NumberSetting("TargetDistance", 3, 0.5, 5, 0.5));
    private final BoolSetting preferNearest = add(new BoolSetting("PreferNearest", true));
    private final NumberSetting placeRange = add(new NumberSetting("PlaceRange", 4.5, 1, 6, 0.5));
    private final NumberSetting breakRange = add(new NumberSetting("BreakRange", 3, 1, 6, 0.5));
    private final NumberSetting placeDelay = add(new NumberSetting("PlaceDelay", 5, 1, 20, 1));
    private final NumberSetting breakDelay = add(new NumberSetting("BreakDelay", 5, 1, 20, 1));
    private final NumberSetting minAge = add(new NumberSetting("MinAge", 0, 0, 20, 1));
    private final ModeSetting handMode = add(new ModeSetting("Hand", "Auto", "Auto", "Main", "Off"));
    private final BoolSetting pauseOnUse = add(new BoolSetting("PauseOnUse", true));
    private final BoolSetting groundOnly = add(new BoolSetting("GroundOnly", false));
    private final NumberSetting minHealth = add(new NumberSetting("MinHealth", 8, 0, 20, 1));
    private final NumberSetting reserve = add(new NumberSetting("ReserveHP", 2, 1, 20, 1));
    private final BoolSetting dryRun = add(new BoolSetting("DryRun", false));
    private final NumberSetting minDamage = add(new NumberSetting("MinDamage", 8, 1, 85, 1));
    private final NumberSetting maxSelf = add(new NumberSetting("MaxSelf", 6, 0, 20, 1));
    private final BoolSetting diagnostics = add(new TraceSwitch("Diagnostics", false, false, "Diagnostics off"));

    private ClientWorld world;
    private int waitTicks;
    private String lastState;
    private String rejected;
    private int places, breaks;
    private int lastHint = -100;
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public CrystalAura() {
        super("CrystalAura", "Place and break end crystals near mobs", Category.COMBAT);
    }

    @Override
    public void onDisable() {
        closeTrace("module disabled");
        reset();
    }

    private void reset() {
        if (diagnostics.get() && (places > 0 || breaks > 0))
            VantuzClient.LOGGER.info("[crys] attempts place={} break={}", places, breaks);
        places = breaks = 0;
        lastHint = -100;
        clearPending();
        cancelAnchor();
        world = null;
        waitTicks = 0;
        lastState = null;
    }

    private void state(String value) {
        if (!diagnostics.get() && !dryRun.get()) lastState = null;
        else if (!value.equals(lastState)) {
            VantuzClient.LOGGER.info("[crys] {}", value);
            lastState = value;
        }
    }

    @Override
    public void onTickStart() {
        if (trace != null) trace.nextTick();
        if (world != mc.world) {
            closeTrace(mc.world == null ? "disconnect" : "world changed");
            reset();
            world = mc.world;
        }
        var player = mc.player;
        syncTrace(player);
        if (world == null || player == null || mc.interactionManager == null) {
            closeTrace("session unavailable");
            clearPending();
            cancelAnchor();
            state("session unavailable");
            return;
        }
        if (!player.isAlive() || player.isSpectator() || mc.currentScreen != null
                || !mc.isWindowFocused() || mc.isPaused()) {
            closeTrace("paused or player unavailable");
            clearPending();
            cancelAnchor();
            state("paused");
            return;
        }
        if (!diagnostics.get() && !dryRun.get()) lastState = null;
        if (pendingPlayer != player || !semi.get() || manual.get() || !detonate.get()) clearPending();
        if (diagnostics.get() && !pending.isEmpty()) {
            startTrace(player);
            for (var entry : pending) {
                if (!trace.tracking(entry.pos().asLong()))
                    trace.adopt(entry.pos().asLong(), entry.pos().toShortString(),
                            entry.crystal() == null ? -1 : entry.crystal().getId());
            }
        }
        if (trace != null) trace.advance(this::sampleCrystal);
        if (!pending.isEmpty()) observeCrystals(player);
        if (anchor != null) {
            tickAnchor(player);
            return;
        }
        if (manual.get()) waitTicks = 0;
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        if (!manual.get() && !place.get() && !detonate.get()) {
            state("Place and Break disabled");
            return;
        }
        if (!manual.get()) {
            if (pauseOnUse.get() && player.isUsingItem()) {
                state("using item");
                return;
            }
            if (groundOnly.get() && !player.isOnGround()) {
                state("not on ground");
                return;
            }
            if (!semi.get() && !player.isCreative() && player.getHealth() < minHealth.get()) {
                state("below MinHealth");
                return;
            }
        }
        if (semi.get() && !manual.get()) {
            if (detonate.get()) tickSemi(player);
            else state("semi: Break disabled");
            return;
        }
        double radius = Math.max(placeRange.get(), breakRange.get());
        Box nearby = player.getBoundingBox().expand(radius);
        MobEntity target = null;
        double bestRank = Double.POSITIVE_INFINITY;
        Vec3d look = player.getRotationVec(1);
        double cutoff = Math.cos(Math.toRadians(fov.get() / 2));
        for (MobEntity mob : world.getEntitiesByClass(MobEntity.class, player.getBoundingBox().expand(targetRange.get()),
                m -> m.isAlive() && !m.isRemoved() && (!hostileOnly.get() || m instanceof Monster))) {
            double d = player.squaredDistanceTo(mob);
            if (d > targetRange.get() * targetRange.get()) continue;
            Vec3d direction = mob.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
            double alignment = Math.clamp(look.dotProduct(direction), -1.0, 1.0);
            if (alignment < cutoff || (visibleOnly.get() && !player.canSee(mob))) continue;
            double rank = priority.is("Health") ? mob.getHealth()
                    : priority.is("Crosshair") ? -alignment : d;
            if (rank < bestRank) {
                target = mob;
                bestRank = rank;
            }
        }
        if (manual.get()) {
            inspect(target);
            return;
        }
        rejected = null;
        if (target == null) {
            state("no nearby mob");
            return;
        }

        EndCrystalEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        var crystals = world.getEntitiesByClass(EndCrystalEntity.class, nearby, c -> c.isAlive() && !c.isRemoved());
        if (detonate.get()) {
            for (var crystal : crystals) {
                if (crystal.age < minAge.get() || !player.canInteractWithEntity(crystal, 0) || !player.canSee(crystal)
                        || crystal.getBoundingBox().squaredMagnitude(player.getEyePos()) > breakRange.get() * breakRange.get()) continue;
                double score = score(crystal.getEntityPos(), target);
                if (score > bestScore) {
                    bestScore = score;
                    best = crystal;
                }
            }
        }
        if (best != null) {
            if (dryRun.get()) {
                preview("break", best.getBlockPos(), target, bestScore);
                return;
            }
            breaks++;
            mc.interactionManager.attackEntity(player, best);
            player.swingHand(Hand.MAIN_HAND);
            action("break requested", best.getBlockPos(), target, breakDelay);
            return;
        }
        if (!place.get()) {
            state(rejected == null ? "no eligible crystal" : "break: " + rejected);
            return;
        }
        Vec3d targetPos = target.getEntityPos();
        if (crystals.stream().anyMatch(c -> c.squaredDistanceTo(targetPos) < 36)) {
            state(rejected == null ? "nearby crystal already present" : "break: " + rejected);
            return;
        }
        Hand hand = !handMode.is("Off") && player.getMainHandStack().isOf(Items.END_CRYSTAL) ? Hand.MAIN_HAND
                : !handMode.is("Main") && player.getOffHandStack().isOf(Items.END_CRYSTAL) ? Hand.OFF_HAND : null;
        if (hand == null) {
            state("hold an end crystal");
            return;
        }
        rejected = null;
        var positions = new ArrayList<BlockHitResult>();
        var candidates = new ArrayList<PlacementRank>();
        boolean outsideDistance = false;
        Vec3d eye = player.getEyePos();
        double reach = Math.min(placeRange.get(), player.getBlockInteractionRange());
        BlockPos center = target.getBlockPos();
        int checked = 0;
        for (BlockPos base : BlockPos.iterateOutwards(center.down(), 3, 2, 3)) {
            var block = world.getBlockState(base);
            if (!block.isOf(Blocks.OBSIDIAN) && !block.isOf(Blocks.BEDROCK)) continue;
            BlockPos above = base.up();
            Vec3d point = Vec3d.ofBottomCenter(above);
            if (eye.squaredDistanceTo(point) > reach * reach || !world.isAir(above)
                    || !world.getWorldBorder().contains(base)
                    || !world.getOtherEntities(null, new Box(above).stretch(0, 1, 0)).isEmpty()) continue;
            var ray = world.raycast(new RaycastContext(eye, point.add(0, -0.01, 0),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            if (ray.getType() != HitResult.Type.BLOCK || !ray.getBlockPos().equals(base)
                    || ray.getSide() != Direction.UP) continue;
            Box bounds = Box.of(point.add(0, 1, 0), 2, 2, 2);
            if (detonate.get() && (!player.canInteractWithEntityIn(bounds, 0)
                    || bounds.squaredMagnitude(eye) > breakRange.get() * breakRange.get())) continue;
            double distance = point.distanceTo(targetPos);
            if (!PlacementRank.inRange(distance, targetDistance.get())) {
                outsideDistance = true;
                continue;
            }
            var candidate = evaluate(point, target, distance);
            if (candidate != null) {
                candidates.add(candidate);
                positions.add(ray);
            }
            if (++checked == 24) break;
        }
        int index = PlacementRank.select(candidates, placePriority.get(), preferNearest.get());
        if (index < 0) {
            state(checked > 0 ? "place: " + rejected
                    : outsideDistance ? "place: outside TargetDistance" : "no clear visible base");
            return;
        }
        BlockHitResult hit = positions.get(index);
        var chosen = candidates.get(index);
        if (diagnostics.get() || dryRun.get()) {
            VantuzClient.LOGGER.info("[crys] placement mode={} distance={} damage={} self={} candidates={}",
                    placePriority.get(), chosen.distance(), chosen.dealt(), chosen.self(), candidates.size());
        }
        if (dryRun.get()) {
            preview("place", hit.getBlockPos(), target, chosen.value(placePriority.get()));
            return;
        }
        places++;
        if (mc.interactionManager.interactBlock(player, hand, hit).isAccepted()) {
            player.swingHand(hand);
            action("place accepted locally", hit.getBlockPos(), target, placeDelay);
        } else {
            waitTicks = placeDelay.get().intValue() - 1;
            state("place rejected");
        }
    }

    private void preview(String event, BlockPos pos, LivingEntity target, double score) {
        waitTicks = 19;
        VantuzClient.LOGGER.info("[crys] preview {} pos={} target={} score={}", event, pos, target.getId(), score);
    }

    private void action(String event, BlockPos pos, LivingEntity target, NumberSetting delay) {
        waitTicks = delay.get().intValue() - 1;
        lastState = null;
        if (diagnostics.get()) VantuzClient.LOGGER.info("[crys] {} pos={} target={}", event, pos, target.getId());
    }

    private double score(Vec3d point, LivingEntity target) {
        var result = evaluate(point, target, 0);
        return result == null ? Double.NEGATIVE_INFINITY : result.dealt() - result.self();
    }

    private double selfDamage(Vec3d point) {
        var player = mc.player;
        double self = 0;
        if (!player.isCreative()) {
            self = damage(point, player);
            if (world.getDifficulty() == Difficulty.HARD) self *= 1.5;
            if (!(self <= maxSelf.get())) {
                reject("MaxSelf (before armor)");
                return Double.NaN;
            }
            if (!(self + reserve.get() < player.getHealth() + player.getAbsorptionAmount())) {
                reject("ReserveHP (before armor)");
                return Double.NaN;
            }
        }
        return self;
    }

    private PlacementRank evaluate(Vec3d point, LivingEntity target, double distance) {
        double self = selfDamage(point);
        if (!Double.isFinite(self)) return null;
        double dealt = damage(point, target);
        return dealt >= minDamage.get() ? new PlacementRank(distance, dealt, self) : reject("MinDamage (before armor)");
    }

    private void clearPending() {
        pending.clear();
        pendingPlayer = null;
    }

    public boolean canTrackCrystal(ClientPlayerEntity player, BlockPos base) {
        if (!semi.get() || manual.get() || !detonate.get() || player != mc.player
                || world == null || mc.world != world || mc.currentScreen != null
                || !mc.isWindowFocused() || !player.isAlive() || player.isSpectator()) return false;
        BlockState block = world.getBlockState(base);
        BlockPos pos = base.up();
        if (!block.isOf(Blocks.OBSIDIAN) && !block.isOf(Blocks.BEDROCK)) return false;
        return world.isAir(pos) && world.getOtherEntities(null, new Box(pos).stretch(0, 1, 0)).isEmpty();
    }

    public void crystalPlaced(ClientPlayerEntity player, BlockPos pos) {
        syncTrace(player);
        if (pendingPlayer != player) clearPending();
        pendingPlayer = player;
        pending.removeIf(entry -> entry.pos().equals(pos));
        if (pending.size() >= 8) {
            if (trace != null) trace.skip(pending.getFirst().pos().asLong(), "pending capacity");
            pending.removeFirst();
        }
        if (diagnostics.get() && semi.get() && !manual.get() && detonate.get()
                && world == mc.world && world != null && player == mc.player) {
            startTrace(player);
            trace.click(pos.asLong(), pos.toShortString());
        }
        pending.add(new ManualCrystal(pos.toImmutable(), player.age, null));
        state("semi: waiting for crystal");
    }

    // Vanilla does not send an owner. Bind a fresh placement to one entity, never a later replacement.
    private void observeCrystals(ClientPlayerEntity player) {
        for (int i = pending.size() - 1; i >= 0; i--) {
            var entry = pending.get(i);
            int elapsed = player.age - entry.tick();
            var pos = entry.pos();
            var crystal = entry.crystal();
            if (elapsed < 0 || elapsed > (crystal == null ? SEMI_SPAWN_TICKS : SEMI_TRACK_TICKS)) {
                if (trace != null) trace.skip(pos.asLong(), elapsed < 0 ? "clock discontinuity"
                        : crystal == null ? "spawn timeout" : "tracked crystal expired");
                state(crystal == null ? "semi: spawn timeout" : "semi: tracked crystal expired");
                pending.remove(i);
                continue;
            }
            Vec3d center = Vec3d.ofBottomCenter(pos);
            if (crystal != null) {
                if (!crystal.isAlive() || crystal.isRemoved() || world.getEntityById(crystal.getId()) != crystal
                        || crystal.squaredDistanceTo(center) > 0.0001) {
                    if (trace != null) trace.skip(pos.asLong(), "tracked instance no longer eligible; cause unknown");
                    pending.remove(i);
                }
                continue;
            }
            var matches = world.getEntitiesByClass(EndCrystalEntity.class, new Box(pos),
                    c -> c.isAlive() && !c.isRemoved() && c.squaredDistanceTo(center) <= 0.0001);
            if (matches.size() > 1) {
                if (trace != null) trace.skip(pos.asLong(), "ambiguous spawn");
                state("semi: ambiguous crystal");
                pending.remove(i);
            } else if (matches.size() == 1) {
                pending.set(i, new ManualCrystal(pos, player.age, matches.getFirst()));
                if (trace != null) trace.spawn(pos.asLong(), matches.getFirst().getId());
                else if (diagnostics.get()) VantuzClient.LOGGER.info("[crys] semi spawn pos={} ticks={}", pos, elapsed);
            }
        }
    }

    private void tickSemi(ClientPlayerEntity player) {
        if (pending.isEmpty()) {
            state("semi: waiting for manual placement");
            return;
        }
        for (int i = 0; i < pending.size(); i++) {
            var crystal = pending.get(i).crystal();
            if (crystal == null) continue;
            if (crystal.age < minAge.get()) {
                if (trace != null) trace.waiting(pending.get(i).pos().asLong(), "waiting for MinAge");
                state("semi: waiting for MinAge");
                continue;
            }
            if (!player.canInteractWithEntity(crystal, 0)) {
                if (trace != null) trace.waiting(pending.get(i).pos().asLong(), "outside vanilla reach");
                state("semi: outside vanilla reach");
                continue;
            }
            if (crystal.getBoundingBox().squaredMagnitude(player.getEyePos()) > breakRange.get() * breakRange.get()) {
                if (trace != null) trace.waiting(pending.get(i).pos().asLong(), "outside BreakRange");
                state("semi: outside BreakRange");
                continue;
            }
            if (!player.canSee(crystal)) {
                if (trace != null) trace.waiting(pending.get(i).pos().asLong(), "crystal hidden");
                state("semi: crystal hidden");
                continue;
            }
            // Semi follows the manual placement even when estimated damage would be lethal.
            var entry = pending.remove(i);
            if (dryRun.get()) {
                if (trace != null) trace.skip(entry.pos().asLong(), "DryRun");
                VantuzClient.LOGGER.info("[crys] semi preview pos={} hpLimits=off", crystal.getBlockPos());
                return;
            }
            breaks++;
            mc.interactionManager.attackEntity(player, crystal);
            player.swingHand(Hand.MAIN_HAND);
            waitTicks = breakDelay.get().intValue() - 1;
            lastState = null;
            if (trace != null) trace.request(entry.pos().asLong(), entry.pos().toShortString(), crystal, crystal.getId());
            else if (diagnostics.get()) VantuzClient.LOGGER.info("[crys] semi break requested pos={}", crystal.getBlockPos());
            return;
        }
    }

    private boolean anchorAllowed() {
        return autoAnchor.get() && !manual.get() && !dryRun.get()
                && world != null && world == mc.world && world.getRegistryKey() != World.NETHER;
    }

    public void anchorPlaced(ClientPlayerEntity player, BlockPos pos) {
        if (!anchorAllowed() || player != mc.player || !mc.isWindowFocused() || mc.currentScreen != null) return;
        anchor = pos.toImmutable();
        anchorPlayer = player;
        anchorSlot = player.getInventory().getSelectedSlot();
        sequence.start();
        state("anchor: waiting for placement");
    }

    public void anchorConfirmed(ClientWorld source, BlockPos pos, BlockState confirmed) {
        if (anchor == null || source != world || !anchor.equals(pos)) return;
        sequence.confirm(confirmed.isOf(Blocks.RESPAWN_ANCHOR) ? confirmed.get(RespawnAnchorBlock.CHARGES) : -1);
    }

    private void cancelAnchor() {
        sequence.cancel();
        anchor = null;
        anchorPlayer = null;
    }

    private void stopAnchor(String reason) {
        cancelAnchor();
        state(reason);
    }

    private void tickAnchor(ClientPlayerEntity player) {
        var inv = player.getInventory();
        if (!anchorAllowed() || anchorPlayer != player || inv.getSelectedSlot() != anchorSlot
                || player.isSneaking() || player.isUsingItem() || !player.canInteractWithBlockAt(anchor, 0)
                || (groundOnly.get() && !player.isOnGround())
                || (!player.isCreative() && player.getHealth() < minHealth.get())) {
            stopAnchor("anchor: cancelled by player state or settings");
            return;
        }
        var step = sequence.tick();
        if (step == AnchorSequence.Step.IDLE) {
            stopAnchor("anchor: timeout or unexpected block update");
            return;
        }
        if (step != AnchorSequence.Step.CHARGE && step != AnchorSequence.Step.USE) return;
        boolean charging = step == AnchorSequence.Step.CHARGE;
        var block = world.getBlockState(anchor);
        if (!block.isOf(Blocks.RESPAWN_ANCHOR) || block.get(RespawnAnchorBlock.CHARGES) != (charging ? 0 : 1)) {
            stopAnchor("anchor: unexpected charge count");
            return;
        }
        if (player.getOffHandStack().isOf(Items.GLOWSTONE)) {
            stopAnchor("anchor: move offhand glowstone to hotbar");
            return;
        }
        int glow = -1;
        int other = -1;
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.isOf(Items.GLOWSTONE)) glow = i;
            else if (!stack.isEmpty() && !stack.isOf(Items.RESPAWN_ANCHOR) && other < 0) other = i;
        }
        if (other < 0 || (charging && glow < 0)) {
            stopAnchor("anchor: need glowstone and another item in hotbar");
            return;
        }
        var ray = world.raycast(new RaycastContext(player.getEyePos(), Vec3d.ofCenter(anchor),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        if (ray.getType() != HitResult.Type.BLOCK || !ray.getBlockPos().equals(anchor)) {
            stopAnchor("anchor: no line of sight");
            return;
        }
        int original = inv.getSelectedSlot();
        try {
            inv.setSelectedSlot(charging ? glow : other);
            var result = mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, ray);
            if (!result.isAccepted()) {
                stopAnchor("anchor: interaction rejected");
                return;
            }
            player.swingHand(Hand.MAIN_HAND);
            if (charging) state("anchor: one charge requested");
            else stopAnchor("anchor: use requested");
        } finally {
            inv.setSelectedSlot(original);
        }
    }

    private PlacementRank reject(String reason) {
        if (rejected == null) rejected = reason;
        else if (!rejected.contains(reason)) rejected += ", " + reason;
        return null;
    }

    // Only vanilla handles clicks while inspecting the crosshair.
    private void inspect(MobEntity target) {
        var player = mc.player;
        if (player.age - lastHint < 10 && player.age >= lastHint) return;
        lastHint = player.age;
        Vec3d origin;
        String label;
        if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof EndCrystalEntity crystal) {
            origin = crystal.getEntityPos();
            label = "Кристалл";
        } else if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getSide() == Direction.UP && (world.getBlockState(hit.getBlockPos()).isOf(Blocks.OBSIDIAN)
                || world.getBlockState(hit.getBlockPos()).isOf(Blocks.BEDROCK))) {
            BlockPos above = hit.getBlockPos().up();
            if (!world.isAir(above) || !world.getOtherEntities(null, new Box(above).stretch(0, 1, 0)).isEmpty()) {
                state("manual: occupied");
                player.sendMessage(Text.literal("Над основанием занято"), true);
                return;
            }
            origin = Vec3d.ofBottomCenter(above);
            label = "Основание";
        } else {
            state("manual: aim at crystal or top of base");
            return;
        }
        if (marker.get()) {
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6;
                world.addParticleClient(ParticleTypes.END_ROD, origin.x + 0.4 * Math.cos(angle),
                        origin.y + 0.06, origin.z + 0.4 * Math.sin(angle), 0, 0.005, 0);
            }
        }
        double self = player.isCreative() ? 0 : protectedDamage(origin, player);
        String other = target == null ? "нет цели" : String.format(Locale.ROOT, "%s ≈ %.1f",
                target.getName().getString(), protectedDamage(origin, target));
        String hint = String.format(Locale.ROOT, "%s | %s | себе ≈ %.1f HP", label, other, self);
        player.sendMessage(Text.literal(hint), true);
        if (diagnostics.get()) state("manual: " + hint);
    }

    private double protectedDamage(Vec3d origin, LivingEntity entity) {
        float raw = (float) damage(origin, entity);
        if (entity == mc.player) {
            raw = switch (world.getDifficulty()) {
                case PEACEFUL -> 0;
                case EASY -> Math.min(raw, raw / 2 + 1);
                case NORMAL -> raw;
                case HARD -> raw * 1.5f;
            };
        }
        float reduced = DamageUtil.getDamageLeft(entity, raw, world.getDamageSources().explosion(null, null),
                entity.getArmor(), (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));
        var resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) reduced *= Math.max(0, 1 - 0.2f * (resistance.getAmplifier() + 1));
        int protection = 0;
        for (var slot : ARMOR) {
            for (var enchant : entity.getEquippedStack(slot).getEnchantments().getEnchantmentEntries()) {
                if (enchant.getKey().matchesKey(Enchantments.PROTECTION)) protection += enchant.getIntValue();
                if (enchant.getKey().matchesKey(Enchantments.BLAST_PROTECTION)) protection += 2 * enchant.getIntValue();
            }
        }
        return DamageUtil.getInflictedDamage(reduced, protection);
    }

    // Vanilla 1.21.11 ExplosionBehavior.calculateDamage, power 6, before armor and effects.
    private static double damage(Vec3d origin, LivingEntity entity) {
        double distance = entity.getEntityPos().distanceTo(origin);
        if (distance > 12) return 0;
        return rawDamage(distance, ExplosionImpl.calculateReceivedDamage(origin, entity));
    }

    static double rawDamage(double distance, double exposure) {
        if (!(distance >= 0 && distance <= 12 && exposure >= 0 && exposure <= 1)) return Double.NaN;
        double impact = (1 - distance / 12) * exposure;
        return 42 * impact * (impact + 1) + 1;
    }
}
