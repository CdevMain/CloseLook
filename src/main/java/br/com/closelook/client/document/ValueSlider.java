package br.com.closelook.client.document;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** Controle deslizante com valor real entre {@code min} e {@code max}. */
public class ValueSlider extends AbstractSliderButton {
    private final double min, max;
    private final DoubleFunction<Component> label;
    private final DoubleConsumer onChange;

    public ValueSlider(int x, int y, int w, int h, double min, double max, double value, DoubleFunction<Component> label,
                       DoubleConsumer onChange) {
        super(x, y, w, h, Component.empty(), (Math.max(min, Math.min(max, value)) - min) / (max - min));
        this.min = min;
        this.max = max;
        this.label = label;
        this.onChange = onChange;
        updateMessage();
    }

    public double real() {
        return min + value * (max - min);
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(real()));
    }

    @Override
    protected void applyValue() {
        onChange.accept(real());
    }
}
