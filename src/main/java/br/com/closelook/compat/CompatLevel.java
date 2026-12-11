package br.com.closelook.compat;

/**
 * Nível de compatibilidade de um item de outro mod:
 * <ul>
 *     <li>NATIVE: integração específica implementada;</li>
 *     <li>GENERIC: leitura das informações por formatos comuns de NBT;</li>
 *     <li>UNSUPPORTED: o item é tratado como objeto comum, sem acesso ao conteúdo.</li>
 * </ul>
 */
public enum CompatLevel {
    NATIVE, GENERIC, UNSUPPORTED;

    public String translationKey() {
        return "closelook.compat.level." + name().toLowerCase();
    }

    public static CompatLevel byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return UNSUPPORTED;
        }
    }
}
