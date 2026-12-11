package br.com.closelook.question;

/** Enumerações do módulo de perguntas, reunidas para manter as chaves de tradução num só lugar. */
public final class QuestionEnums {
    private QuestionEnums() {
    }

    private static <E extends Enum<E>> E parse(Class<E> c, String name, E fallback) {
        try {
            return Enum.valueOf(c, name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return fallback;
        }
    }

    /** Escolha única, escolha múltipla, resposta escrita, senha/código. */
    public enum Type {
        SINGLE, MULTIPLE, WRITTEN, CODE;

        public boolean isChoice() {
            return this == SINGLE || this == MULTIPLE;
        }

        public String translationKey() {
            return "closelook.question.type." + name().toLowerCase();
        }

        public static Type byName(String n) {
            return parse(Type.class, n, WRITTEN);
        }
    }

    /** Individual (padrão), coletiva ou competitiva. */
    public enum Mode {
        INDIVIDUAL, COLLECTIVE, COMPETITIVE;

        public String translationKey() {
            return "closelook.question.mode." + name().toLowerCase();
        }

        public static Mode byName(String n) {
            return parse(Mode.class, n, INDIVIDUAL);
        }
    }

    /** Quem pode consultar as respostas enviadas (independente da modalidade). */
    public enum Visibility {
        PRIVATE, TEAM, INVESTIGATION, PUBLIC;

        public String translationKey() {
            return "closelook.question.visibility." + name().toLowerCase();
        }

        public static Visibility byName(String n) {
            return parse(Visibility.class, n, PRIVATE);
        }
    }

    /** Efeito visual ao acertar. */
    public enum Effect {
        NONE, TITLE, TOTEM, PARTICLES;

        public String translationKey() {
            return "closelook.question.effect." + name().toLowerCase();
        }

        public static Effect byName(String n) {
            return parse(Effect.class, n, TITLE);
        }
    }
}
