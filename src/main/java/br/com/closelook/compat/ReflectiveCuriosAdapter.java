package br.com.closelook.compat;

import br.com.closelook.CloseLook;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Curios sem dependência de compilação: as classes do Curios são acessadas por reflexão, e só quando o mod
 * está carregado. Suporta a API nova ({@code CuriosApi.getCuriosInventory}) e a antiga
 * ({@code CuriosApi.getCuriosHelper().getEquippedCurios}). Qualquer falha desativa a integração em silêncio.
 */
public final class ReflectiveCuriosAdapter implements CuriosAdapter {
    private final Method inventory;
    @Nullable
    private final Method helper;
    private volatile boolean broken;

    private ReflectiveCuriosAdapter(Method inventory, @Nullable Method helper) {
        this.inventory = inventory;
        this.helper = helper;
    }

    @Nullable
    public static ReflectiveCuriosAdapter create() {
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            try {
                return new ReflectiveCuriosAdapter(api.getMethod("getCuriosInventory", LivingEntity.class), null);
            } catch (NoSuchMethodException e) {
                Method h = api.getMethod("getCuriosHelper");
                Method eq = h.getReturnType().getMethod("getEquippedCurios", LivingEntity.class);
                return new ReflectiveCuriosAdapter(eq, h);
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            CloseLook.LOGGER.warn("Close Look: Curios instalado, mas a API não foi reconhecida; integração desativada", e);
            return null;
        }
    }

    @Override
    public List<ItemStack> equipped(LivingEntity entity) {
        List<ItemStack> out = new ArrayList<>();
        if (broken) return out;
        try {
            Object result = helper == null ? inventory.invoke(null, entity) : inventory.invoke(helper.invoke(null), entity);
            if (!(result instanceof LazyOptional<?> lazy)) return out;
            Object value = lazy.resolve().orElse(null);
            if (value != null && !(value instanceof IItemHandler)) value = value.getClass().getMethod("getEquippedCurios").invoke(value);
            if (value instanceof IItemHandler h)
                for (int i = 0; i < h.getSlots(); i++) out.add(h.getStackInSlot(i));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken = true;
            CloseLook.LOGGER.warn("Close Look: leitura dos slots do Curios falhou; integração desativada", e);
        }
        return out;
    }
}
