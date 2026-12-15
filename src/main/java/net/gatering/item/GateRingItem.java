package net.gatering.item;

import net.gatering.GateConfig;
import net.gatering.logic.GateLogic;
import net.gatering.registry.GateItems;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 관문 반지 본체.
 * 웨이포인트 10칸은 아이템 NBT "Waypoints" (NbtList, 칸마다 {Name, Dim, X, Y, Z, Yaw, Pitch}, 빈 칸은 빈 compound).
 * 반지를 넘겨주면 저장한 장소 목록도 같이 넘어간다.
 */
public class GateRingItem extends Item {
    public static final String NBT_WAYPOINTS = "Waypoints";

    public GateRingItem(Settings settings) {
        super(settings);
    }

    public static boolean isRing(ItemStack s) {
        return s.isOf(GateItems.GATE_RING);
    }

    public static ItemStack held(LivingEntity e) {
        if (isRing(e.getMainHandStack())) return e.getMainHandStack();
        if (isRing(e.getOffHandStack())) return e.getOffHandStack();
        return ItemStack.EMPTY;
    }

    // ───────────────────────── 웨이포인트 ─────────────────────────

    public record Waypoint(String name, String dim, double x, double y, double z, float yaw, float pitch) {}

    private static NbtList list(ItemStack s, boolean create) {
        NbtCompound n = create ? s.getOrCreateNbt() : s.getNbt();
        NbtList l = n == null ? new NbtList() : n.getList(NBT_WAYPOINTS, NbtElement.COMPOUND_TYPE);
        while (l.size() < GateConfig.WAYPOINT_SLOTS) l.add(new NbtCompound());
        if (create) n.put(NBT_WAYPOINTS, l);
        return l;
    }

    @Nullable
    public static Waypoint get(ItemStack s, int slot) {
        if (slot < 0 || slot >= GateConfig.WAYPOINT_SLOTS) return null;
        NbtCompound c = list(s, false).getCompound(slot);
        if (!c.contains("Dim")) return null;
        return new Waypoint(c.getString("Name"), c.getString("Dim"), c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"),
                c.getFloat("Yaw"), c.getFloat("Pitch"));
    }

    public static void set(ItemStack s, int slot, @Nullable Waypoint w) {
        if (slot < 0 || slot >= GateConfig.WAYPOINT_SLOTS) return;
        NbtList l = list(s, true);
        NbtCompound c = new NbtCompound();
        if (w != null) {
            c.putString("Name", w.name());
            c.putString("Dim", w.dim());
            c.putDouble("X", w.x());
            c.putDouble("Y", w.y());
            c.putDouble("Z", w.z());
            c.putFloat("Yaw", w.yaw());
            c.putFloat("Pitch", w.pitch());
        }
        l.set(slot, c);
    }

    public static int count(ItemStack s) {
        int n = 0;
        for (int i = 0; i < GateConfig.WAYPOINT_SLOTS; i++) if (get(s, i) != null) n++;
        return n;
    }

    // ───────────────────────── 우클릭: 포털 열기 / 웅크리고 우클릭: 전부 닫기 ─────────────────────────

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            if (user.isSneaking()) GateLogic.closeAll(sp, true);
            else GateLogic.placePortal(sp);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.gate_ring.saved", count(stack), GateConfig.WAYPOINT_SLOTS).formatted(Formatting.GOLD));
        for (String k : new String[]{"place", "close", "cut", "step", "shutter", "menu"}) {
            tooltip.add(Text.translatable("tooltip.gate_ring.ctrl." + k).formatted(Formatting.DARK_GRAY));
        }
    }
}
