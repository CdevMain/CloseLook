package br.com.closelook.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/**
 * Configurações do Close Look.
 * <p>
 * SERVER: regras de segurança e limites. É uma config por mundo (serverconfig) e nunca é
 * alterável pelo cliente. CLIENT: preferências visuais locais, sem efeito em permissões.
 */
public final class CloseLookConfig {

    public static final ForgeConfigSpec SERVER_SPEC;
    public static final Server SERVER;
    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    static {
        ForgeConfigSpec.Builder sb = new ForgeConfigSpec.Builder();
        SERVER = new Server(sb);
        SERVER_SPEC = sb.build();
        ForgeConfigSpec.Builder cb = new ForgeConfigSpec.Builder();
        CLIENT = new Client(cb);
        CLIENT_SPEC = cb.build();
    }

    private CloseLookConfig() {
    }

    public static final class Server {
        public final ForgeConfigSpec.IntValue investigationsPerPlayer;
        public final ForgeConfigSpec.IntValue sampleShelfDays;
        public final ForgeConfigSpec.BooleanValue allowSharing;
        public final ForgeConfigSpec.BooleanValue allowInvites;
        public final ForgeConfigSpec.BooleanValue playerIcons;
        public final ForgeConfigSpec.IntValue adminPermissionLevel;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> adminPlayers;
        public final ForgeConfigSpec.BooleanValue loreTracking;
        public final ForgeConfigSpec.BooleanValue loreOutlines;
        public final ForgeConfigSpec.IntValue maxDocumentsPerPlayer;
        public final ForgeConfigSpec.IntValue maxElementsPerInvestigation;
        public final ForgeConfigSpec.IntValue maxAttachmentsPerInvestigation;
        public final ForgeConfigSpec.IntValue saveIntervalSeconds;
        public final ForgeConfigSpec.BooleanValue automaticBackups;
        public final ForgeConfigSpec.IntValue backupsPerPlayer;

        public final ForgeConfigSpec.BooleanValue allowBookImport;
        public final ForgeConfigSpec.IntValue booksPerPlayer;

        Server(ForgeConfigSpec.Builder b) {
            b.push("investigations");
            investigationsPerPlayer = b.comment("Número padrão de investigações que cada jogador pode criar. O administrador pode definir limites individuais com /closelook limit.")
                    .defineInRange("investigationsPerPlayer", 4, 0, 1000);
            maxElementsPerInvestigation = b.comment("Limite de anexos/elementos em um único quadro investigativo.")
                    .defineInRange("maxElementsPerInvestigation", 256, 1, 10000);
            maxDocumentsPerPlayer = b.comment("Limite de documentos criados por jogador.")
                    .defineInRange("maxDocumentsPerPlayer", 500, 1, 100000);
            maxAttachmentsPerInvestigation = b.comment("Limite de anexos (documentos, fotografias e fichas) em um quadro.")
                    .defineInRange("maxAttachmentsPerInvestigation", 128, 1, 10000);
            b.pop();

            b.push("sharing");
            allowSharing = b.comment("Permite compartilhar investigações com outros jogadores.")
                    .define("allowSharing", true);
            allowInvites = b.comment("Permite enviar convites. Desativado, apenas administradores adicionam participantes.")
                    .define("allowInvites", true);
            b.pop();

            b.push("admin");
            adminPermissionLevel = b.comment("Nível de permissão (op) mínimo para ser administrador (DM) do Close Look.")
                    .defineInRange("adminPermissionLevel", 2, 0, 4);
            adminPlayers = b.comment("UUIDs de jogadores que são administradores do Close Look independentemente do nível de op.")
                    .defineListAllowEmpty("adminPlayers", List.of(), o -> o instanceof String);
            b.pop();

            b.push("books");
            allowBookImport = b.comment("Permite que os jogadores importem livros do Project Gutenberg pelo link (o servidor baixa de www.gutenberg.org).")
                    .define("allowBookImport", true);
            booksPerPlayer = b.comment("Quantos livros cada jogador pode enviar ao servidor. Administradores não têm limite; pegar um exemplar de um livro que já está no servidor não conta.")
                    .defineInRange("booksPerPlayer", 5, 0, 10000);
            b.pop();

            b.push("lore");
            loreTracking = b.comment("Ativa o rastreamento de objetos e documentos de lore.")
                    .define("loreTracking", true);
            loreOutlines = b.comment("Ativa contornos visuais de objetos de lore.")
                    .define("loreOutlines", true);
            b.pop();

            b.push("persistence");
            saveIntervalSeconds = b.comment("Intervalo, em segundos, para gravar no disco dados alterados do Close Look (além do autosave do mundo).")
                    .defineInRange("saveIntervalSeconds", 60, 10, 3600);
            automaticBackups = b.comment("Gera backup individual por jogador a cada inicialização do servidor.")
                    .define("automaticBackups", true);
            backupsPerPlayer = b.comment("Quantidade de backups diários mantidos por jogador (a especificação exige 2).")
                    .defineInRange("backupsPerPlayer", 2, 2, 2);
            b.pop();

            b.push("lab");
            playerIcons = b.comment("Jogadores comuns podem desenhar no papelzinho de ícones (administradores sempre podem). Também em /closelook icons.")
                    .define("playerIcons", true);
            sampleShelfDays = b.comment("Dias do Minecraft até uma amostra colhida estragar e não servir mais para análise (0 = nunca).")
                    .defineInRange("sampleShelfDays", 20, 0, 10000);
            b.pop();
        }
    }

    public enum DocumentDisplayMode {COMPACT, HOVER, FIXED}

    public static final class Client {
        public final ForgeConfigSpec.DoubleValue uiScale;
        public final ForgeConfigSpec.DoubleValue soundVolume;
        public final ForgeConfigSpec.BooleanValue typewriterSound;
        public final ForgeConfigSpec.BooleanValue animations;
        public final ForgeConfigSpec.BooleanValue visualEffects;
        public final ForgeConfigSpec.BooleanValue staticMeshes;
        public final ForgeConfigSpec.DoubleValue defaultZoom;
        public final ForgeConfigSpec.EnumValue<DocumentDisplayMode> documentDisplayMode;

        Client(ForgeConfigSpec.Builder b) {
            b.push("interface");
            uiScale = b.comment("Escala das interfaces do Close Look.").defineInRange("uiScale", 1.0, 0.5, 2.0);
            animations = b.comment("Animações discretas nas interfaces.").define("animations", true);
            visualEffects = b.comment("Efeitos visuais (confirmações, destaques).").define("visualEffects", true);
            staticMeshes = b.comment("Guardar os objetos parados prontos na placa de vídeo (muito mais quadros por segundo em salas cheias).",
                    "Desligue se outro mod de vídeo os mostrar errado.").define("staticMeshes", true);
            defaultZoom = b.comment("Zoom inicial do quadro investigativo.").defineInRange("defaultZoom", 1.0, 0.25, 3.0);
            documentDisplayMode = b.comment("Modo padrão de exibição de documentos no quadro.")
                    .defineEnum("documentDisplayMode", DocumentDisplayMode.COMPACT);
            b.pop();
            b.push("audio");
            soundVolume = b.comment("Volume dos efeitos sonoros do Close Look.").defineInRange("soundVolume", 1.0, 0.0, 1.0);
            typewriterSound = b.comment("Som das teclas da máquina de escrever (clec, clec) e do sininho.").define("typewriterSound", true);
            b.pop();
        }
    }

    /** Lê uma opção sem falhar antes de a configuração ser carregada (usa o padrão nesse caso). */
    private static <T> T read(java.util.function.Supplier<ForgeConfigSpec.ConfigValue<T>> value) {
        ForgeConfigSpec.ConfigValue<T> v = value.get();
        try {
            return v.get();
        } catch (IllegalStateException e) {
            return v.getDefault();
        }
    }

    public static boolean loreTracking() {
        return read(() -> SERVER.loreTracking);
    }

    public static boolean loreOutlines() {
        return read(() -> SERVER.loreOutlines);
    }

    public static boolean automaticBackups() {
        return read(() -> SERVER.automaticBackups);
    }

    public static int backupsPerPlayer() {
        return read(() -> SERVER.backupsPerPlayer);
    }

    public static int maxAttachments() {
        return read(() -> SERVER.maxAttachmentsPerInvestigation);
    }

    public static double uiScale() {
        return read(() -> CLIENT.uiScale);
    }

    public static boolean animations() {
        return read(() -> CLIENT.animations);
    }

    public static boolean visualEffects() {
        return read(() -> CLIENT.visualEffects);
    }

    public static boolean staticMeshes() {
        return read(() -> CLIENT.staticMeshes);
    }

    public static float soundVolume() {
        return read(() -> CLIENT.soundVolume).floatValue();
    }
}
