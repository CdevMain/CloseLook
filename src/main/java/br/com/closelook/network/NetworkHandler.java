package br.com.closelook.network;

import br.com.closelook.CloseLook;
import br.com.closelook.network.packets.C2SCreateInvestigation;
import br.com.closelook.network.packets.S2CImageData;
import br.com.closelook.network.packets.S2CImageUploadResult;
import br.com.closelook.network.packets.S2CDocumentGone;
import br.com.closelook.network.packets.S2CDocumentView;
import br.com.closelook.network.packets.C2SRequestImage;
import br.com.closelook.network.packets.C2SImageUpload;
import br.com.closelook.network.packets.C2SCreateDocument;
import br.com.closelook.network.packets.C2SDocumentOp;
import br.com.closelook.network.packets.C2SCloseDocument;
import br.com.closelook.network.packets.C2SOpenDocument;
import br.com.closelook.network.packets.C2SOpenBoard;
import br.com.closelook.network.packets.C2SAttachExternal;
import br.com.closelook.network.packets.C2SBoardOp;
import br.com.closelook.network.packets.C2SCharacterOp;
import br.com.closelook.network.packets.C2SCreateCharacter;
import br.com.closelook.network.packets.S2CCharacterGone;
import br.com.closelook.network.packets.S2CCharacterView;
import br.com.closelook.network.packets.S2CBoardSnapshot;
import br.com.closelook.network.packets.S2CBoardDelta;
import br.com.closelook.network.packets.C2SRequestMembers;
import br.com.closelook.network.packets.C2SSearchPlayers;
import br.com.closelook.network.packets.C2SInvitePlayer;
import br.com.closelook.network.packets.C2SRespondInvite;
import br.com.closelook.network.packets.C2SRequestInvites;
import br.com.closelook.network.packets.C2SCancelInvite;
import br.com.closelook.network.packets.C2SMemberAction;
import br.com.closelook.network.packets.C2STransferOwnership;
import br.com.closelook.network.packets.C2SCloseView;
import br.com.closelook.network.packets.S2CMembersView;
import br.com.closelook.network.packets.S2CPlayerSearch;
import br.com.closelook.network.packets.S2CInviteList;
import br.com.closelook.network.packets.S2CInviteNotification;
import br.com.closelook.network.packets.S2CAccessRevoked;
import br.com.closelook.network.packets.C2SLinkBlock;
import br.com.closelook.network.packets.C2SOpenInvestigation;
import br.com.closelook.network.packets.C2SRequestInvestigationList;
import br.com.closelook.network.packets.C2SUnlinkBlock;
import br.com.closelook.network.packets.C2SUpdateInvestigationInfo;
import br.com.closelook.network.packets.S2CInvestigationList;
import br.com.closelook.network.packets.S2COpenInvestigation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Canal de rede do Close Look. Cliente e servidor precisam ter a mesma versão de protocolo.
 * Pacotes C2S são apenas pedidos: o servidor sempre revalida identidade e permissões.
 */
public final class NetworkHandler {
    public static final String PROTOCOL = "24";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(CloseLook.id("main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static int nextId = 0;

    private NetworkHandler() {
    }

    public static void register() {
        CHANNEL.messageBuilder(C2SRequestInvestigationList.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestInvestigationList::encode).decoder(C2SRequestInvestigationList::decode)
                .consumerMainThread(C2SRequestInvestigationList::handle).add();
        CHANNEL.messageBuilder(C2SCreateInvestigation.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCreateInvestigation::encode).decoder(C2SCreateInvestigation::decode)
                .consumerMainThread(C2SCreateInvestigation::handle).add();
        CHANNEL.messageBuilder(C2SOpenInvestigation.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SOpenInvestigation::encode).decoder(C2SOpenInvestigation::decode)
                .consumerMainThread(C2SOpenInvestigation::handle).add();
        CHANNEL.messageBuilder(C2SLinkBlock.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SLinkBlock::encode).decoder(C2SLinkBlock::decode)
                .consumerMainThread(C2SLinkBlock::handle).add();
        CHANNEL.messageBuilder(C2SUnlinkBlock.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SUnlinkBlock::encode).decoder(C2SUnlinkBlock::decode)
                .consumerMainThread(C2SUnlinkBlock::handle).add();
        CHANNEL.messageBuilder(C2SUpdateInvestigationInfo.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SUpdateInvestigationInfo::encode).decoder(C2SUpdateInvestigationInfo::decode)
                .consumerMainThread(C2SUpdateInvestigationInfo::handle).add();

        CHANNEL.messageBuilder(S2CInvestigationList.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CInvestigationList::encode).decoder(S2CInvestigationList::decode)
                .consumerMainThread(S2CInvestigationList::handle).add();
        CHANNEL.messageBuilder(S2COpenInvestigation.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2COpenInvestigation::encode).decoder(S2COpenInvestigation::decode)
                .consumerMainThread(S2COpenInvestigation::handle).add();
        // Fase 3: compartilhamento
        CHANNEL.messageBuilder(C2SRequestMembers.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestMembers::encode).decoder(C2SRequestMembers::decode)
                .consumerMainThread(C2SRequestMembers::handle).add();
        CHANNEL.messageBuilder(C2SSearchPlayers.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSearchPlayers::encode).decoder(C2SSearchPlayers::decode)
                .consumerMainThread(C2SSearchPlayers::handle).add();
        CHANNEL.messageBuilder(C2SInvitePlayer.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SInvitePlayer::encode).decoder(C2SInvitePlayer::decode)
                .consumerMainThread(C2SInvitePlayer::handle).add();
        CHANNEL.messageBuilder(C2SRespondInvite.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRespondInvite::encode).decoder(C2SRespondInvite::decode)
                .consumerMainThread(C2SRespondInvite::handle).add();
        CHANNEL.messageBuilder(C2SRequestInvites.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestInvites::encode).decoder(C2SRequestInvites::decode)
                .consumerMainThread(C2SRequestInvites::handle).add();
        CHANNEL.messageBuilder(C2SCancelInvite.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCancelInvite::encode).decoder(C2SCancelInvite::decode)
                .consumerMainThread(C2SCancelInvite::handle).add();
        CHANNEL.messageBuilder(C2SMemberAction.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SMemberAction::encode).decoder(C2SMemberAction::decode)
                .consumerMainThread(C2SMemberAction::handle).add();
        CHANNEL.messageBuilder(C2STransferOwnership.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2STransferOwnership::encode).decoder(C2STransferOwnership::decode)
                .consumerMainThread(C2STransferOwnership::handle).add();
        CHANNEL.messageBuilder(C2SCloseView.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCloseView::encode).decoder(C2SCloseView::decode)
                .consumerMainThread(C2SCloseView::handle).add();
        CHANNEL.messageBuilder(S2CMembersView.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CMembersView::encode).decoder(S2CMembersView::decode)
                .consumerMainThread(S2CMembersView::handle).add();
        CHANNEL.messageBuilder(S2CPlayerSearch.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CPlayerSearch::encode).decoder(S2CPlayerSearch::decode)
                .consumerMainThread(S2CPlayerSearch::handle).add();
        CHANNEL.messageBuilder(S2CInviteList.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CInviteList::encode).decoder(S2CInviteList::decode)
                .consumerMainThread(S2CInviteList::handle).add();
        CHANNEL.messageBuilder(S2CInviteNotification.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CInviteNotification::encode).decoder(S2CInviteNotification::decode)
                .consumerMainThread(S2CInviteNotification::handle).add();
        CHANNEL.messageBuilder(S2CAccessRevoked.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CAccessRevoked::encode).decoder(S2CAccessRevoked::decode)
                .consumerMainThread(S2CAccessRevoked::handle).add();
        // Fase 4: quadro investigativo
        CHANNEL.messageBuilder(C2SOpenBoard.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SOpenBoard::encode).decoder(C2SOpenBoard::decode)
                .consumerMainThread(C2SOpenBoard::handle).add();
        CHANNEL.messageBuilder(C2SBoardOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SBoardOp::encode).decoder(C2SBoardOp::decode)
                .consumerMainThread(C2SBoardOp::handle).add();
        CHANNEL.messageBuilder(S2CBoardSnapshot.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CBoardSnapshot::encode).decoder(S2CBoardSnapshot::decode)
                .consumerMainThread(S2CBoardSnapshot::handle).add();
        CHANNEL.messageBuilder(S2CBoardDelta.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CBoardDelta::encode).decoder(S2CBoardDelta::decode)
                .consumerMainThread(S2CBoardDelta::handle).add();
        // Fase 5: Document Engine
        CHANNEL.messageBuilder(C2SOpenDocument.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SOpenDocument::encode).decoder(C2SOpenDocument::decode)
                .consumerMainThread(C2SOpenDocument::handle).add();
        CHANNEL.messageBuilder(C2SCloseDocument.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCloseDocument::encode).decoder(C2SCloseDocument::decode)
                .consumerMainThread(C2SCloseDocument::handle).add();
        CHANNEL.messageBuilder(C2SDocumentOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SDocumentOp::encode).decoder(C2SDocumentOp::decode)
                .consumerMainThread(C2SDocumentOp::handle).add();
        CHANNEL.messageBuilder(C2SCreateDocument.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCreateDocument::encode).decoder(C2SCreateDocument::decode)
                .consumerMainThread(C2SCreateDocument::handle).add();
        CHANNEL.messageBuilder(C2SImageUpload.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SImageUpload::encode).decoder(C2SImageUpload::decode)
                .consumerMainThread(C2SImageUpload::handle).add();
        CHANNEL.messageBuilder(C2SRequestImage.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestImage::encode).decoder(C2SRequestImage::decode)
                .consumerMainThread(C2SRequestImage::handle).add();
        CHANNEL.messageBuilder(S2CDocumentView.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CDocumentView::encode).decoder(S2CDocumentView::decode)
                .consumerMainThread(S2CDocumentView::handle).add();
        CHANNEL.messageBuilder(S2CDocumentGone.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CDocumentGone::encode).decoder(S2CDocumentGone::decode)
                .consumerMainThread(S2CDocumentGone::handle).add();
        CHANNEL.messageBuilder(S2CImageUploadResult.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CImageUploadResult::encode).decoder(S2CImageUploadResult::decode)
                .consumerMainThread(S2CImageUploadResult::handle).add();
        CHANNEL.messageBuilder(S2CImageData.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CImageData::encode).decoder(S2CImageData::decode)
                .consumerMainThread(S2CImageData::handle).add();
        // Fase 6: fichas, livros e fotografias
        CHANNEL.messageBuilder(C2SAttachExternal.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SAttachExternal::encode).decoder(C2SAttachExternal::decode)
                .consumerMainThread(C2SAttachExternal::handle).add();
        CHANNEL.messageBuilder(C2SCharacterOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCharacterOp::encode).decoder(C2SCharacterOp::decode)
                .consumerMainThread(C2SCharacterOp::handle).add();
        CHANNEL.messageBuilder(C2SCreateCharacter.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCreateCharacter::encode).decoder(C2SCreateCharacter::decode)
                .consumerMainThread(C2SCreateCharacter::handle).add();
        CHANNEL.messageBuilder(S2CCharacterView.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CCharacterView::encode).decoder(S2CCharacterView::decode)
                .consumerMainThread(S2CCharacterView::handle).add();
        CHANNEL.messageBuilder(S2CCharacterGone.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CCharacterGone::encode).decoder(S2CCharacterGone::decode)
                .consumerMainThread(S2CCharacterGone::handle).add();
        // Fase 7: Bloco de Arquivo e pastas
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SArchiveOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SArchiveOp::encode).decoder(br.com.closelook.network.packets.C2SArchiveOp::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SArchiveOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SFolderOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SFolderOp::encode).decoder(br.com.closelook.network.packets.C2SFolderOp::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SFolderOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CArchiveView.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CArchiveView::encode).decoder(br.com.closelook.network.packets.S2CArchiveView::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CArchiveView::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CFolderView.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CFolderView::encode).decoder(br.com.closelook.network.packets.S2CFolderView::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CFolderView::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CFolderGone.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CFolderGone::encode).decoder(br.com.closelook.network.packets.S2CFolderGone::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CFolderGone::handle).add();
        // Fase 8: documentos físicos no mundo
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SWorldDocOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SWorldDocOp::encode).decoder(br.com.closelook.network.packets.C2SWorldDocOp::decode).consumerMainThread(br.com.closelook.network.packets.C2SWorldDocOp::handle).add();
        // Fase 9: perguntas e respostas
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SQuestionOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SQuestionOp::encode).decoder(br.com.closelook.network.packets.C2SQuestionOp::decode).consumerMainThread(br.com.closelook.network.packets.C2SQuestionOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CQuestionData.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CQuestionData::encode).decoder(br.com.closelook.network.packets.S2CQuestionData::decode).consumerMainThread(br.com.closelook.network.packets.S2CQuestionData::handle).add();
        // Pasta lida como livro
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CFolderBookPage.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CFolderBookPage::encode).decoder(br.com.closelook.network.packets.S2CFolderBookPage::decode).consumerMainThread(br.com.closelook.network.packets.S2CFolderBookPage::handle).add();
        // Fase 10: painel da DM
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SAdminOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SAdminOp::encode).decoder(br.com.closelook.network.packets.C2SAdminOp::decode).consumerMainThread(br.com.closelook.network.packets.C2SAdminOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CAdminData.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CAdminData::encode).decoder(br.com.closelook.network.packets.S2CAdminData::decode).consumerMainThread(br.com.closelook.network.packets.S2CAdminData::handle).add();
        // Fase 11: backups
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SBackupOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SBackupOp::encode).decoder(br.com.closelook.network.packets.C2SBackupOp::decode).consumerMainThread(br.com.closelook.network.packets.C2SBackupOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CBackupList.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CBackupList::encode).decoder(br.com.closelook.network.packets.S2CBackupList::decode).consumerMainThread(br.com.closelook.network.packets.S2CBackupList::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CInsertConfirm.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CInsertConfirm::encode).decoder(br.com.closelook.network.packets.S2CInsertConfirm::decode).consumerMainThread(br.com.closelook.network.packets.S2CInsertConfirm::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SStampCreate.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SStampCreate::encode).decoder(br.com.closelook.network.packets.C2SStampCreate::decode).consumerMainThread(br.com.closelook.network.packets.C2SStampCreate::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SRecorderAction.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SRecorderAction::encode).decoder(br.com.closelook.network.packets.C2SRecorderAction::decode).consumerMainThread(br.com.closelook.network.packets.C2SRecorderAction::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2STypewriterOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2STypewriterOp::encode).decoder(br.com.closelook.network.packets.C2STypewriterOp::decode).consumerMainThread(br.com.closelook.network.packets.C2STypewriterOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2COpenFrameCrop.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2COpenFrameCrop::encode).decoder(br.com.closelook.network.packets.S2COpenFrameCrop::decode).consumerMainThread(br.com.closelook.network.packets.S2COpenFrameCrop::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SFrameCrop.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SFrameCrop::encode).decoder(br.com.closelook.network.packets.C2SFrameCrop::decode).consumerMainThread(br.com.closelook.network.packets.C2SFrameCrop::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SOpenWallSheet.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SOpenWallSheet::encode).decoder(br.com.closelook.network.packets.C2SOpenWallSheet::decode).consumerMainThread(br.com.closelook.network.packets.C2SOpenWallSheet::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SChairTurn.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SChairTurn::encode).decoder(br.com.closelook.network.packets.C2SChairTurn::decode).consumerMainThread(br.com.closelook.network.packets.C2SChairTurn::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SSampleFingerprint.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SSampleFingerprint::encode).decoder(br.com.closelook.network.packets.C2SSampleFingerprint::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SSampleFingerprint::handle).add();
        // Livros importados
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SBookOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SBookOp::encode).decoder(br.com.closelook.network.packets.C2SBookOp::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SBookOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CBook.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CBook::encode).decoder(br.com.closelook.network.packets.S2CBook::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CBook::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CTapeSound.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CTapeSound::encode).decoder(br.com.closelook.network.packets.S2CTapeSound::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CTapeSound::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CRecorderHud.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CRecorderHud::encode).decoder(br.com.closelook.network.packets.S2CRecorderHud::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CRecorderHud::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SMarkers.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SMarkers::encode).decoder(br.com.closelook.network.packets.C2SMarkers::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SMarkers::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.S2CMarkers.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(br.com.closelook.network.packets.S2CMarkers::encode).decoder(br.com.closelook.network.packets.S2CMarkers::decode)
                .consumerMainThread(br.com.closelook.network.packets.S2CMarkers::handle).add();
        // Laboratório: microscópio e montagem de vírus
        CHANNEL.messageBuilder(br.com.closelook.lab.C2SLabOp.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.lab.C2SLabOp::encode).decoder(br.com.closelook.lab.C2SLabOp::decode)
                .consumerMainThread(br.com.closelook.lab.C2SLabOp::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.lab.C2SMedicineLabel.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.lab.C2SMedicineLabel::encode).decoder(br.com.closelook.lab.C2SMedicineLabel::decode)
                .consumerMainThread(br.com.closelook.lab.C2SMedicineLabel::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.carry.C2SCaseCode.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.carry.C2SCaseCode::encode).decoder(br.com.closelook.carry.C2SCaseCode::decode)
                .consumerMainThread(br.com.closelook.carry.C2SCaseCode::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.carry.C2SCaseName.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.carry.C2SCaseName::encode).decoder(br.com.closelook.carry.C2SCaseName::decode)
                .consumerMainThread(br.com.closelook.carry.C2SCaseName::handle).add();
        CHANNEL.messageBuilder(br.com.closelook.network.packets.C2SPaperIcon.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(br.com.closelook.network.packets.C2SPaperIcon::encode).decoder(br.com.closelook.network.packets.C2SPaperIcon::decode)
                .consumerMainThread(br.com.closelook.network.packets.C2SPaperIcon::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
