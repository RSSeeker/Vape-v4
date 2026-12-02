#!/usr/bin/env python3
"""Audit the InevitableClient build against the pinned v4.21.58 source and EXE.

No executable is run: the two PE resources (EXE -> DLL -> JAR) are read as
bytes. This check verifies inventories and compiled class/resource equality;
it cannot replace a Minecraft runtime test or prove identical behavior.
"""

import argparse
from collections import Counter
import hashlib
import io
from pathlib import Path
import re
import struct
import subprocess
import sys
import zipfile


ORIGINAL_SHA256 = "9b77e8ae1bddb6296e5d773d19ecada341fe93ac8ef39559bddcca7a4b945482"
BASE_COMMIT = "36aa9fb4890b2845de3452f008a334d0d08b774f"

# Reviewed InevitableClient presentation and compatibility changes.
# Pin their complete contents so an unrelated change cannot hide inside an
# approved file. Deliberate future changes require a fresh parity review.
APPROVED_SOURCES = {
    'gg/vape/reflect/MinecraftRuntimeGuard.java': 'd02d1eea3d0e815f26cd96bc02f1f2bb04be910fa34174a9ca0952742e11ff77',
    'gg/vape/reflect/Vanilla262Mappings.java': 'b27d5e66be139b311f8534fa55699066e684c2d893dfef2e6e50ecd0e6dd0eca',
    'gg/vape/Vape.java': '9caf8b600c45f4e1b1951639d5deb65a565a3fbb0a8f91f768cec4a421de6345',
    'gg/vape/config/ClientSettings.java': '952394203b5bbf400c33696608cd7028e6ec6c148af174b02a9e430d95ead701',
    'gg/vape/config/LocalConfigStore.java': 'df29ef1462ef8b05ddfa8a61f38f24be1012549965d4fb9ddc3f37f556c054b2',
    'gg/vape/config/PublicProfileSettings.java': 'ad84092706c242e2ec7f02a7a8855a35f11cb25f95cf1e584c317e051e430b3b',
    'gg/vape/deeplearn/DeepLearningEngine.java': '1f64241b3890d23bc2af56745ca70d551f6a3da906173bd7c520e0172ca20309',
    'gg/vape/deeplearn/ModelManager.java': 'c560128cf229a70d79b094948653e6e8f554162729d63ea46b52297e071f997e',
    'gg/vape/deeplearn/models/MlpModel.java': '8cd6d37060266e275a3e0713991d0efbde06223439aeb71b54c5c88a5b9d2474',
    'gg/vape/event/impl/EventRenderWorldPassExecutorDrain.java': '64f504db1a0f4d4d366edeae82e05c08de59ef1d29802e1a0cb92d380b3f2991',
    'gg/vape/friend/ui/FriendRequestsPanel.java': '9ab1ea7fc6b8b8fbd108ed5bb551b54477516d35ad3478f83b58c0656e13349e',
    'gg/vape/friend/ui/OnlineFriendsFrame.java': '5ab0b2357e2b3770c8e23fd92b2593d97073ddd15f73556cee29ba86a1a86de7',
    'gg/vape/friend/ui/PartyMemberEntryComponent.java': 'a377edfc155ff2a9ffa9d446276b10f27b117f9dd08e8fdddbfac36e079eb8bd',
    'gg/vape/manager/client/GlobalSettingsController.java': '8ab4935e5b7953c4b6f447532c723c3e422d46443409ba1d5055ad29dce949d5',
    'gg/vape/manager/client/OnlineConnectionManager.java': '8b428132251e5af2eca91e861af33de721a0707ce0f3fb9d8ce66d981b385df2',
    'gg/vape/manager/client/OnlineSettings.java': 'af6318641bfe2af5cb97304f25e24ceb58d9b6c589ada61f1d0184ecba07ad68',
    'gg/vape/mapping/JavassistMappingTask.java': 'dc86afb17202af0dd75004739f6e77391fff9e69247ae0bdacdff8104bae1d06',
    'gg/vape/notification/NotificationSoundPlayer.java': '7da78b2b84033e44828797e091eb1a27e90d9d9c3648b9b5d61c24326d73e09c',
    'gg/vape/runtime/NativeBridge.java': '83c483039f1387b7324383fcc94f4967d4356678bb575c89041e1a44a9f95145',
    'gg/vape/service/VapeServiceApplication.java': 'd8e7531cbe4e83cb6ecf48b00825bbaf1cc403a1d920f4e95e8f218beff5ab39',
    'gg/vape/service/VapeServiceLauncher.java': '86693044f0ea3e5455983a6bf32d9d77ba7a07459c32d5c30bfca473928d4d12',
    'gg/vape/service/http/LegacyHttpServer.java': '5e024bda6742cef48aef842d7371a32eda82196abd3ac86f977d8abb7149ccd0',
    'gg/vape/sync/SyncThread.java': 'ccf72bb93d6075eb2b3e477731b50b789d1bdd4e3a12e3a092d94ebf6586e053',
    'gg/vape/tutorial/TutorialWelcomePanel.java': 'f5c318bbba116ce700393b82b3c1a5dae75e8132a01fa7d07d8d7688cac124e3',
    'gg/vape/tutorial/page/HudTutorialPage.java': '63aa7878b6d12af68447822d6d80e320c7ac40c30df18f0a747c29779d343310',
    'gg/vape/tutorial/page/ModulesTutorialPage.java': 'd1b698ef4c848f5ebdb2d7d7bf899ceda131b1679bf712cbdfed4fef5da46aa8',
    'gg/vape/ui/click/frame/impl/ClientSettingsComponentFactory.java': '6fc262edf6260a7b3a55f1755a7c8865b887c2bcadcb9389fff1696957455154',
    'gg/vape/ui/click/frame/impl/ClientSettingsFrame.java': '9f981a9d5329720e72610d403001af2f85048aa42a42a3d76fc84c81efb13e10',
    'gg/vape/ui/click/frame/impl/ClientSettingsSearchFrameHeader.java': 'f408a22ab098bd8f0c7563fba2754934cd5b6bf7f9a20398188be80ef8b8a4fc',
    'gg/vape/ui/click/frame/impl/main/ClickGuiFriendsFriendCardFactory.java': '43ab6c2d76fe11f26409d68fd05efb3f68dfbe9bcb6e1c14d985da503228d2f3',
    'gg/vape/ui/click/frame/impl/main/ClickGuiFriendsPage.java': '25c0a52583ae608f55459ef0ad1af392326e46d976cea9cc2bc90bc1c96985d0',
    'gg/vape/ui/click/frame/impl/main/ClickGuiFriendsThemeConfigFactory.java': '4ba31a446211ecf0bcd58611e736651ef3936ba5331a7339fd88f039863cdd49',
    'gg/vape/ui/click/frame/impl/main/ClickGuiMainFrameHeaderActionComponent.java': 'bd03b966196cc15b1afd7df6a5c8ba2239a8916fc7f0d9676d0dbcb7bf70003c',
    'gg/vape/ui/click/frame/impl/main/ClickGuiOverlaySpecFactoryA.java': '7dab75785fc4539832561f43c06bc96b35c4952ebf8500d06cca21818c217323',
    'gg/vape/ui/click/frame/impl/online/OnlineAccountLinkCodePageComponent.java': 'fe5b59474931ed35a509fec59138da591947e96cfa55df186d0d9b6ac6453fb6',
    'gg/vape/ui/click/frame/impl/online/OnlineAccountUnavailablePageComponent.java': 'e9a4017b5f0d7d53f9583804fe937c20bfcbbf77ddcb3ae8841e9568f9ad4c68',
    'gg/vape/ui/click/frame/impl/online/OnlineConnectionRetryPageComponent.java': 'c6972148235f2731fe093abfaf8edf685c64bee18f4c4bf335ad9da77815b548',
    'gg/vape/ui/click/frame/impl/online/OnlineConnectionSettingsFrame.java': '95bd3bb4068dd8abba09c6e711f46f283fa3be26902aabfded12967586cedb57',
    'gg/vape/ui/theme/ThemeColors.java': '55fa65915668a91d913f185387f5828c7682ab610268c1aee3fc166baaecb97a',
    'gg/vape/utils/network/AnticheatProfile.java': '1954e7755d9e936b2264b93a22836eeadf7c678f584510ba292e2c72d626bd8d',
    'gg/vape/utils/network/OutboundPacketPipeline.java': '1b991f5cd372546b2412b71cca30f8985834fa35fddd71e902ff04d0074be5b7',
    'gg/vape/utils/render/OpenGlDeviceInfo.java': 'abeb2fc96b3d007dad7405d79d17722213f7574fde98dc52a6e705eea04fdcfe',
    'gg/vape/utils/render/RemoteImageHttpDownloader.java': '2b702fa731df3ee54a02ee35238b643522e6986c620e250757d2ffc39ab83c62',
    'gg/vape/utils/render/RenderBatchManager.java': '645b1e34c96cf27758314f80cde946fa855e67c5f04abcfac94bdce02432be3b',
}

# Reviewed behavioral improvements, module branding edits, and additions.
# Complete content hashes remain mandatory.
APPROVED_ENHANCEMENTS = {
    # Modern Freecam terrain, camera snapshot and lifecycle hooks.
    'gg/vape/mapping/MappedClasses.java': 'c06fecb079e33aa6d2d418724651960461266e482279f462c33f2e13980c4b8f',
    'gg/vape/module/render/Freecam.java': '284eb2a10fa7186a7579cd995f097588674277a303a891a6a585c1fe4d3b6185',
    'gg/vape/mapping/FreecamCameraStateMappingTask.java': '4e0b7bacf604213e473220abc1470bee9604cca8a2ff903648ee0f6732453d43',
    'gg/vape/mapping/FreecamOptionsMappingTask.java': '6a1313dc3beeac641939781c2b8fb6858b75d1069586cc52b38b5a937eede86e',
    'gg/vape/mapping/FreecamTerrainGraphMappingTask.java': 'a5849ca5c6c6b92432c4a5c386a07c139ed23ddbf487bd879139156c37dd9d46',
    'gg/vape/mapping/FreecamTerrainInjection.java': 'ecb080699b09160a857861b50ff43c51a8c96577e10cd1d706566a49c926e896',
    'gg/vape/mapping/FreecamSodiumMappingTask.java': '52fb295f9a3bb9a44ff7f16a4ea33822fa27645768e04ad30b886cc41448b5f5',
    'gg/vape/module/render/camera/FreecamTerrainHooks.java': 'a6d878cd83a852a73491c790928604bf97dc9fe1f10022e7fadfd6e17ca9a3ca',
    # Profile, local-friend and online-request reliability changes.
    'gg/vape/friend/Friend.java': '9cccc907f91d21b891678397907c7f6d359c2cae10297ed669ef2c7718342a81',
    'gg/vape/friend/FriendEntry.java': '3c42d882f1d84ce2569754d11b0f5db53c7b8b8f0448a5f6619aa2ffe849576d',
    'gg/vape/friend/FriendRequestManager.java': 'da17b03f84b633a5787a7681c8d7496815b5b42532f3aca0f74f3029e063b665',
    'gg/vape/friend/FriendRequestService.java': 'da0778dd69990ed363911a670cafa1f1293e79637b11585c4893fe64a50017dd',
    'gg/vape/friend/OnlineFriend.java': '5cfee4a3e2c715c9ca01c2df62ca4706e33a4602413fda8f83453c85d2850e62',
    'gg/vape/friend/OnlineFriendCache.java': '3fe57b1abeaa29d1be8510479762077d70ef36793fafc42efce280c268225797',
    'gg/vape/friend/ui/AddFriendInputPanel.java': 'cab8ffa2865f3decc5e4b481ea2b9707784b5aa4f0af7ace635fa0267da1f415',
    'gg/vape/friend/ui/FriendRequestListPanel.java': 'c755e89f22a28d93c1e87ae956a9001958953d6e70888b3f849b3c3f0746dd31',
    'gg/vape/friend/ui/FriendSettingsAddFriendInputComponent.java': '18bc8167e1fa0003261b2d9de68106cd0fa2c4a16e6d0ee0a55117a0d703a62a',
    'gg/vape/friend/ui/OnlineFriendActionPanel.java': 'a50dd5c0a2af2f2967276c15ce9b2435812e8398fbfd7b9e95b2847319e6fd33',
    'gg/vape/friend/ui/OnlineFriendUiHelper.java': '49d80eaf2e8cd90d75a8294ba1785a656e79225384f462baeccbc6b6ded65ce3',
    'gg/vape/manager/client/FriendManager.java': '9b9efc14fd83981b8735ba941fc605d3b37dd6aed63011ed3fd756ab8611325b',
    'gg/vape/manager/client/OnlineFriendManager.java': '360f7c79d43cb3a0bec4c882004096fa4b7cd9b9db0ad596929102811d7170a3',
    'gg/vape/protocol/ZeusClient.java': '65eb1d71258403a1ef37140c8ffeef78463585064bde080243bb81374925013b',
    'gg/vape/protocol/ZeusConnectionManager.java': '41ba0428033521fba9e8eef080354ff69cd90ce72206ef99d3ab26b05a5d3fdb',
    'gg/vape/protocol/event/OnlineEventDispatcher.java': '2db1d5ed56513fd291553a6566d7f26678ab380857808a75e9706747a1841975',
    'gg/vape/service/zeus/ZeusClientHandler.java': '819056e3b106f0acc37102d07b508beb439cfce981375f483e5d7512e28e1671',
    'gg/vape/utils/network/InboundPingQueue.java': '46bcc16773878ff923dfbbd90ca2e567665bfec39fda2d2e34bcbc00266b73d8',
    'gg/vape/module/utility/InventoryFill.java': 'b2f73ae124d08f146b1b9e4cb57a60813b0fa758d41f628b6014e71758509ca3',
    'gg/vape/module/combat/KnockbackDelay.java': '3e641d532e6f2b77b23fe8ba570eca8e826cec740f5032feb9749be239a8f366',
    'gg/vape/module/blatant/Backtrack.java': 'c960d604768534e8180a0e21d08519d050ec8c7e32ad8d777aed5c56f7e60490',
    'gg/vape/event/impl/EventPostAttack.java': '643261f1dbf26af0d91c9d1fb58770dc4d060fd635ccae1dbaebaa9ce896fc57',
    'gg/vape/event/impl/EventPreAttack.java': 'a8ff3c66dcde7927bf4c54e4b366eeeca3171d4c93c4545cea1925d22c28ef40',
    'gg/vape/mapping/AttackClickCallExprEditor.java': 'ab45199a6e0fe4c1ed265d6d0ced52b21928c0db0883759c63adb810d793fa47',
    'gg/vape/mapping/KeyBindingStateEventMappingTask.java': '522914ec964fe1c3c4c892e6e7d305b18736a75d0098f75ad4eaa9bf7fced471',
    'gg/vape/mapping/PrimaryMappingTaskSet.java': 'c85eef7f29e3d19a64a16a3e18074c96e4ccd2e5b30bdbacb975742b72dfd178',
    'gg/vape/module/combat/crystalaura/CrystalAuraTargetSubModule.java': 'ce5f92c07954b9fd61eb2499264b9dacfa555b78296b8fe8b52dabf6c61ce3e9',
    'gg/vape/module/combat/crystalaura/CrystalCycleDelay.java': '0c1df6950ec00809db23489f7f9287140ee875eea37606810f6590ada2e55716',
    'gg/vape/wrapper/impl/KeyBinding.java': 'a91a8f9ccc8a0cd7e1bc9d368bdbaf8f35f69d3eda40c2a8579b487cdcbff9d1',
    'gg/vape/asm/transform/impl/PlayerControllerMPTransformer.java': 'c8be9f13710ceb01d71ff165b6da2d39b906d2c9cc11b31aa65fe722bd975d0a',
    'gg/vape/click/ClickerWorker.java': '683bb3ba99a25b361585ec6b94188c7561bd758e1ea4c6035d95b04fd5d571d1',
    'gg/vape/event/impl/EventClickMouse.java': '196a44858b40fe29608e70370678aed7e349f6dbf45240baba451d9c07ac4087',
    'gg/vape/event/impl/EventPreTick.java': '74ff7b4ea5163a6cab264a9f2e6502a32d4cd6e958794cb9d6330a76bd58a98e',
    'gg/vape/input/AttackClickContext.java': '34c9a22b536172cabffa09d79a3a74b85659f11531c3471a8b2ce837ee861009',
    'gg/vape/mapping/MinecraftTickEventMappingTask.java': 'e94cbd709b117278d6b8e7f1f940e0789e6abe1655e5f37ddc3c9a1ba65379ba',
    'gg/vape/mapping/PlayerControllerMPEventMappingTask.java': '50ef4b74e038fd231baad7d71e3321b6863155f1362437f227ec955e7a794b86',
    'gg/vape/module/combat/ClickerMod.java': 'cd2b25137e11b503469212cb2e0f536442bf6365e7410651023155acc85b1e62',
    'gg/vape/module/combat/CombatSwapCoordinator.java': '5065f592316b179b8bc98ae366b948d59d1f6bce5c04fe0e487a231609591e41',
    'gg/vape/module/combat/ShieldBreaker.java': '16666615d453079dc4eab7f84cf6da49df03dd008bd599fcc399bbb0f97be459',
    'gg/vape/wrapper/impl/Minecraft.java': 'fa81975162a65af6057c756780a898a0edd8eecf81059f6b7029b6f9b6459eee',
    'gg/vape/wrapper/impl/ActiveRenderInfo.java': '8fe653e54680627d469460e433cbdf86199a8ef1606006f4422858b96beb7b34',
    'gg/vape/unmap/ModBendable.java': 'd1e296db0a3742cd31ae944d49d9a187bb20de7d41b391c02c6dd7b68188f625',
    'gg/vape/module/render/hud/FreeLookHudModule.java': 'ba033254cc58055eba87c1b51f6434802cfabcc0c21896ae2f503eca078824b9',
    'gg/vape/module/render/freecam/FreecamModernController.java': 'c5d92fe9d95bce473779b3637accc1ddd4a8e72be645a791c502394bb8e99f2e',
    'gg/vape/module/render/freecam/FreecamLegacyController.java': 'e6531141bb8ddb3bdb83c4a4ad7fc655398482584e7a673caf00996a1462461a',
    'gg/vape/mapping/mappings/MEntityRenderer.java': '53a2b4abbeeee379d32d247defecb88a5001ab524919d0fdbdc3b67ecb1a3395',
    'gg/vape/mapping/mappings/MActiveRenderInfo.java': '0602cf50a331a02d97786f16f71b465cc7f0e5d9ce2a3933aa1fc0a8f08c2649',
    'gg/vape/event/impl/EventRender2D.java': '83962bdcb1f32cc996189f4f3a9e5f0201235afa0556af3de7ba26451bd5a98f',
    'gg/vape/event/impl/EventPreRenderTick.java': '060a97447e5141a8d0b7731942b69f0580964a33362eb5de95dc093b8f477117',
    'gg/vape/mapping/mappings/MMobSpawnerBaseLogic.java': 'c16a81086d68bb00db5f9103a34bb170e38154ab81a7120e95a7b6ad9cb41650',
    'gg/vape/wrapper/impl/MobSpawnerBaseLogic.java': 'd65d9da0eded4cfb738c5572dfe72562c81cf8009d4217cca4c5b5a5246b6e1f',
    'gg/vape/wrapper/impl/World.java': '971b8b61939fd6809d032f24ef33cd1a0f9f236a7293487e00b34b399cb113b6',
    'gg/vape/module/render/BaseFinder.java': 'b95a3152b0f924c9fbfa72a2bd1d42ab7dbc355de6280ee690914c3364a6be2d',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer.java': 'bf53fc049ce053f137acee7fa0136cdf47cef2b640e679afa2a801d0546b02f5',
    'gg/vape/wrapper/impl/LoadedBlockEntitySnapshot.java': 'f0652df614d63ff4235fcb35b88fa49ec2cd27fbf0b77de1538c5820987385e3',
    'gg/vape/api/PublicProfilePartialJsonPayloadBuilder.java': 'a3857df41f87f6e2e82bc87563a44375fb897b65c8d6b42455d9ddcc8438a2ea',
    'gg/vape/brand/InevitableBrand.java': '874d0d95b51970ba647609192bf4db7c84ed177974717555e4970919cce8fe44',
    'gg/vape/brand/InevitablePaths.java': '23f2abc77ff81fd11c72a592a874c32151457451daf0a9cc3f1a0bbc38d9434b',
    'gg/vape/config/ConfigJsonUtils.java': '68a6d60eb5be048c8b4e93d19859f6b4fdf541df1ae7df45a79924b755bd857f',
    'gg/vape/config/ModuleProfileMetadataCodec.java': '080968ecf215907a692ea5e16d58688df918fea9c029ac10947ca97f5e602095',
    'gg/vape/config/Profile.java': '8a39af33ee0ea7b510a6af9d103f30773e1119d34f77be7af1709c461ee56190',
    'gg/vape/config/ProfileDataRetention.java': '39fa81d74a4dc815564bf55a29e6975d57bd55eb48590856f11fbfcb1d6a3f10',
    'gg/vape/config/ProfileModuleSnapshot.java': 'aa746429d4bb6c46d0d1cb7f97a6f477537cd3ad35b159ab3589f9eb8d6ce66c',
    'gg/vape/config/ProfileSnapshot.java': 'a7183b6307116f4651bc385c60a87aa3767657e69f16520861cb565249991f55',
    'gg/vape/input/AttackKeyController.java': 'dcdddbeabcc75b8ae82c30a50116ab8dcf52d2f00b0e8e75d06d0df2fe6a8c3e',
    'gg/vape/input/BindCaptureTask.java': 'fd3a313158d0f57ab9242d27c934747399171e87cb03e4ad7272f3b920c05448',
    'gg/vape/input/BindCaptureThread.java': '4b051bad018cb68f2e479c5d8260d1eef3039c7d00e2429f4c593b5e9dd852ee',
    'gg/vape/manager/ExtensionManager.java': '5857e34e02e964c81b9b7bb73a12a98dedeacf4613c50fdeb42b53edef06b5e2',
    'gg/vape/manager/ModManager.java': '994aadb232235247eadcfcb993777ce77a7522b04de3ee64d5390397626c94e9',
    'gg/vape/manager/client/ProfilesManager.java': '1efdbea16abc502ca5f27825f9510e56a41c0767ceb30cb094ba1d68049d29e2',
    'gg/vape/module/Macro.java': '0250ef85437afe789fa38d81b3ac8c065ee2ba793ddb3d271ad3f4e0966f2a72',
    'gg/vape/module/Mod.java': '79a368b271d15f5f69ad73314e34643ef7cf1e61d610aa19bc20703cba67cd71',
    'gg/vape/module/blatant/antibot/AntiBotBooleanValue.java': '5ab4ce05ca96c352200166646c086b3a2f8e7e8506b3c9674952e87dbbb06a46',
    'gg/vape/module/blatant/antibot/AntiBotModeValue.java': 'b5bc1a11e19c879869869afd449ff52db20e7f30142c6ce48ccfadccd601f8e3',
    'gg/vape/module/combat/AimAssist.java': 'c0c85d176435021790cfa0ccd3ac23aaaae29b1a8a36cc6464b70be0218ffae4',
    'gg/vape/module/combat/AutoMace.java': '775f5dc26feb229f18115366f93b4d77cd8b6533c99fad70d39ecee95c48c026',
    'gg/vape/module/combat/HitSwap.java': '1fe846f3eb3302fb2622d2d9798012994bb18d5f31db9a1719c3b5e5494def33',
    'gg/vape/module/combat/SilentAura.java': '3125c8cc9f2a67ec5fb676c0daf39ec95bf4073a0cd69e01562740d1c44a6107',
    'gg/vape/module/combat/Triggerbot.java': '67251799bbddb7b5a70036dc6eeae7b71d20fd927352012423b6f77221f972c9',
    'gg/vape/module/combat/aimassist/AimAssistKissSubModule.java': '31ff65af290fb0af673f23383a362eb9e71321dfd30be131456560565062247c',
    'gg/vape/module/combat/aimassist/AimAssistRotationSubModule.java': '5b88bc458a7ee1c3034c50cbfb1a0c4403a2bacdd51a7d6a041b3f2fc3aa38bf',
    'gg/vape/module/combat/aimassist/SimpleAimMath.java': 'eccd3ca08cf1a9586d2307313c6b2fb25025c6f6cdcfdceaa17a5fc0b113d598',
    'gg/vape/module/combat/aimassist/AimAssistTargetingSubModule.java': '10ef860d0d172c7dea6a23a91803e8229be2263f25440ae23c72dca173832c33',
    'gg/vape/module/combat/automace/AimSelectionRules.java': '8b25748d4dd7a2db2697c6397f86c428f7ee8c1f38aa202996f2674e480b946d',
    'gg/vape/module/combat/automace/AutoMaceAttackGate.java': 'c1654d7ae21540505a97b20ae07c9871d1141a4c879a1a1a8723aec912186d4f',
    'gg/vape/module/combat/automace/AutoMaceRotationController.java': '875eb671fd24c13467ac5a12f9d15eb5e53e9bf4a4d95eae1c021b5488fed1fc',
    'gg/vape/module/extension/ReloadScriptsModule.java': '77673c39df5d24ca32e9369d7e99b3ef926ea27528f52de19622b4f3fda57133',
    'gg/vape/module/extension/ScriptModule.java': 'd425360c738a98d698cf463948fb46a8fe0e60e42d300064e5bd2d9ebb50dde5',
    'gg/vape/module/none/ClientSettings.java': 'd576003773432a166ba2c170793b4797c21fb7d12c38b4679cf51c054f0f65c8',
    'gg/vape/module/none/ClientSettingsBooleanValue.java': '2fd453fd444d15129e6136db3e17fcb4f18efc6738d0a77684f71be6c6be52d5',
    'gg/vape/module/none/TextGuiSettings.java': '8c33785f12c438de2ac8d8da7a17450172b8ea0b8706d304e2f36c54e0d4b50a',
    'gg/vape/module/render/ESP.java': '159e63733721fe77db533266921926e19850d0fc0a657c5049081aaa9e96c825',
    'gg/vape/module/render/Search.java': '79abd98319fe6178c46aa284e945ef50cd2235c0747405b94b54cc2783ffca5c',
    'gg/vape/module/render/SpawnerFinder.java': '4c474af1ee0ec9d2831532a61d1cfaeadc50ede78dde44b19fa692b5773bb99f',
    'gg/vape/module/render/StorageESP.java': 'c55efe6eed7281efce22d05ac8f2ffffdc3e4631f7209f867a96e7ca102f60b7',
    'gg/vape/module/render/esp/ESP2D.java': '48e6f7272d42d65c3edaccd8f7cfbe2128630cd7cd502ed923e105063189c2cf',
    'gg/vape/module/render/esp/ESP3D.java': '27d1da8ebdd2740b0b5ddf793a8d2cb68c2fed757d8177ba3fc5e64eff6e5b9c',
    'gg/vape/module/render/esp/ESPOutline.java': '9dd15e348e338efcdeccb623e29fa91c0973fc830777bd42ef7091224c78582e',
    'gg/vape/module/render/esp/ESPSkeleton.java': 'c2c74909d2e4a3d8941955e8dfe24df537b9d40b0ccb4f9b9cdee205b64a2b22',
    'gg/vape/module/render/hud/MotionBlur.java': 'ff76fa0206fbf96ba88e7c5269d82de548d32c43185617403bc3413c33ef4271',
    'gg/vape/module/render/search/SearchBlockChunkScanner.java': '30bc10d3baa17c3dc17ffee4d958f933871b35a9fa29b716b641d54e62eee505',
    'gg/vape/module/render/spawnerfinder/SpawnerNameMatcher.java': '0ae96558d2a699b5773eb4708cc5ca79549ecb3dd862e696ea3404c6ec2187c2',
    'gg/vape/module/render/storage/StorageClusterFilter.java': '84b1d5f6befb2427b711634f98363d244e737b66e9a07dfbb7277d72ced5408b',
    'gg/vape/module/utility/inventory/HotbarSlotRuleEditorComponent.java': '720ed9f63bc002441ebe151510f39495fe22bb2dc75f8b2bdac75d6fd8bd22b4',
    'gg/vape/module/utility/inventory/HotbarSlotRuleGroupComponent.java': 'f9ba4b12e2710fce644337d97a25233c0bca2c3a56ed5abb3cf9dea73b6fa845',
    'gg/vape/module/utility/inventory/HotbarSlotRuleGroupSelectClickHandler.java': 'a1c98138983cc123f42cf399cbf9bfbb3617888684ff89de51e4f57e54ada54b',
    'gg/vape/module/utility/inventory/HotbarSlotRuleItemPickerFrame.java': '74a270fe76168a8b3f5eeed72eb99c99a97023c6cb864e0d498b0081935f5a7a',
    'gg/vape/module/utility/inventory/HotbarSlotRuleItemSelectClickHandler.java': '9a36ad9cbdef55e183f70e071228c1668cf6932391c3d9788385d5923a11a3e0',
    'gg/vape/module/utility/inventory/HotbarSlotRuleSlotSelectClickHandler.java': '64aa2d815e0d0c18e94e3118e58a46692705d169426611e8f9631d2e50dff6ed',
    'gg/vape/module/utility/inventory/HotbarSlotRuleValue.java': 'e15783b37bf98f26b563d8d77afad41c383067c5a3f678344522d385f0a39ff9',
    'gg/vape/module/utility/inventory/cleaner/AbstractInventoryFilterRule.java': '568f9e7d38f467d76382aa5656864e5af9e260b3907b49f53fbb477a90932b7c',
    'gg/vape/module/utility/inventory/cleaner/InventoryCleanerProfile.java': '15fa7318e93767ad704830f213bdc141354be4b9c29e10af143e4fd32e2b0051',
    'gg/vape/module/utility/inventory/cleaner/InventoryCleanerProfileValue.java': 'e8019d60c066874922063411a34846c03ac8d17c5fd5a9a15a5fb292ef96ee3f',
    'gg/vape/module/utility/inventory/cleaner/ui/InventoryCleanerPopupFrame.java': '6e2e60bac0b0e635c3cde15ee1d1e840650a41210e4b4fb8b494328a0b1942f6',
    'gg/vape/module/utility/inventory/cleaner/ui/InventoryCleanerProfileRowClickHandler.java': '83d32a622ceb5e347d7319341b7b418350486525be23dd5f6b3fa69098071e96',
    'gg/vape/module/utility/inventory/cleaner/ui/InventoryCleanerProfileValueComponent.java': 'c33a9f007ebefcf3204fc8281f6cd544379a6a2f6339c317019eea09680e955f',
    'gg/vape/module/utility/inventory/cleaner/ui/InventoryFilterRuleEditorFrame.java': 'b217ff2a82efeb58e5a775b78fcdadf8fb9f3bdfbd5146ed31912c96d7491394',
    'gg/vape/module/utility/inventory/cleaner/ui/InventoryFilterRuleEditorPanel.java': '7a0943dfab838305ea1fd48863ac94d3c6594cdd0828b15b5cd5ad30bca5d6dd',
    'gg/vape/rotation/AdaptiveRotationController.java': 'c214a0358b332a0d27c7c41278d975af06e2b7d13b2c5ea48103f9a5f3bcc653',
    'gg/vape/rotation/MouseRotationController.java': '7b90c8a8a3b279ceb06a9b12989fbf0c6e6256ae8074c041e5939f962d887923',
    'gg/vape/rotation/RotationManager.java': '8d8f48842d2c93945b313a8136f504a0c8634c75aa4271d01bc0098e992eeff9',
    'gg/vape/rotation/RotationMath.java': 'ecec256ddc8bbd941725fc807f6a60e89d658dae4166433cdf893c0cd602b18b',
    'gg/vape/script/ScriptRuntimeHost.java': '07d9fc1717e61695ed20c063b5eb589e12b3e12f2aea828301ccca395ad6ed5f',
    'gg/vape/service/store/AccountRecord.java': '5394d929facf5fb8d6516933f7e78acc6d69a20f3c1796638c4f51e485b18d6b',
    'gg/vape/service/store/FileStore.java': 'a65336e4978227aeadcdd7bb2ac60e1e3db17ae203266dc64b2073170b0b9ca1',
    'gg/vape/service/store/ServiceState.java': '6050e217830d755c07f831887921117baccbf6e930768450da4534aeadd1f15e',
    'gg/vape/sync/RemoteProfileData.java': '407be35182ff2e3968460ffe8c9b169d0401d470c817b8f63a41d495a4001975',
    'gg/vape/sync/SyncDebounceWorker.java': '88877e152d11efabf019d73f7876c7aa88fd73d894dd6e31dd9b1e07eb1d3ab1',
    'gg/vape/sync/SyncStoreRequestWorker.java': '69a33176d5250f96cd956fab6cdd143fce0cb63475072ea02ac358a8abd80651',
    'gg/vape/ui/click/animation/ThemeColorAnimation.java': 'd804c3d1337275dc209c0f31f3c5396d2af147db7730b42f348db721c80813dd',
    'gg/vape/ui/click/component/DropdownSelectOptionComponent.java': '9889f979a53ebcad46b86d3f5dc9e081d0971e3b58f3fd6070c6a676190cf07e',
    'gg/vape/ui/click/component/DropdownSelectComponent.java': '78ff3ad33d1cd77dbe362c18ab25bbd2a7a10da76d6c5a97a629d901183f917a',
    'gg/vape/ui/click/component/GuiComponent.java': 'd2c4ae5def4705e7c45fd188ff76f99dc188dbe697bc0f8dac724685fe039da1',
    'gg/vape/ui/click/component/PopupMenuButtonComponent.java': '629ff94c779e2a7cf5c0333b9f1fc64000decee595ea2dc974eb357a45397a37',
    'gg/vape/ui/click/component/SelectableTextRowComponent.java': 'e862973ef581a1ade40b19b37c825b03050ff69ce0f424ae08e527605faaf9cb',
    'gg/vape/ui/click/component/TextInputComponentBase.java': '9287c882486be519377011aeaf634798d152009f5a4ce70f2f1ace46bcd5c56d',
    'gg/vape/ui/click/component/input/BindValueRowComponent.java': '9bfa7d2cf4f3190d5e4b7003ab83963b8a271998e8187d24c770401abfe3e364',
    'gg/vape/ui/click/component/input/BindableInputComponent.java': '6fa9c884a417d7ba6e592013e40e7cc84326bd6cb24f0d7212a20229f60a451c',
    'gg/vape/ui/click/component/input/BindableInputComponentCaptureToggleClickHandler.java': '5cb3d1486d48d958dd8ea4278d08b125be12a700812eb66104e8e6a78a8e4298',
    'gg/vape/ui/click/component/input/BindableInputComponentSavingBindCaptureTask.java': 'c93348e76192f41bb0809353b38567556991727f3ece3ab7be9c00961efdf49e',
    'gg/vape/ui/click/component/module/ModuleComponent.java': 'c84ebc14d2135a8ca95e072295d64a04af68dd8550b4b32171d25a9d3b125924',
    'gg/vape/ui/click/component/module/ModuleComponentSelectModuleClickHandler.java': '13f03b980df02cebb68d043b13af94a54e9f6e251280ab3fef25355968540e96',
    'gg/vape/ui/click/component/module/ModuleComponentToggleModEnabledClickHandler.java': '812c1235b4d3573eeff5b91daa8f8921c83d53257d1519c6bbe5dff7535dfe11',
    'gg/vape/ui/click/component/value/BooleanToggleComponent.java': 'ae1b264d840fc4b1053cdd8b5523fc9c93817e324015deb8a894c3ee1aa7470b',
    'gg/vape/ui/click/component/value/CompactListValueComponent.java': 'a61bba3f94683e008b5f5ff395d3cd8cf2422545b1b7e667e0cebc67ecf19e93',
    'gg/vape/ui/click/component/value/EntityTargetFilterComponent.java': '5e60c68e8c08305aafc06a29f4a5b2dfc74f522e2335f3d781e85f011ed5af45',
    'gg/vape/ui/click/component/value/NumberSliderComponent.java': 'ed5a24ced7cd6cafc5a7ffaa08df102afb05bbe9034fb5e26a1b54c1f57e2ab9',
    'gg/vape/ui/click/component/value/NumberSliderInputHandle.java': '27db828afa63af91114171ab1d2522edc6f926a68476c2e8cc7a45b9c4621f93',
    'gg/vape/ui/click/component/value/RandomRangeSliderComponent.java': 'b053675a31ee2474ae6170aeac6e7629217e6c48686b790881b5a25b9435fab9',
    'gg/vape/ui/click/component/value/RandomRangeSliderInputHandle.java': '507c8b6d7cfc025d24dcbd7f4fccebe37883193179f067a6084132233028b281',
    'gg/vape/ui/click/component/value/ColorValueDropdownComponent.java': '90779af93237dfd4723d05326fac750d9696c38892d2f756a32724f4aa99dc9f',
    'gg/vape/ui/click/component/value/FloatingValueDropdownLayer.java': '677c59287ed640ccd4e65edafd2a326c60d949e863cee1a641f332ad98446037',
    'gg/vape/ui/click/component/value/ListValueComponent.java': '421e5024e7bbc03a24d30dd6a863307854396d94a213b70ded766edeb46d559e',
    'gg/vape/ui/click/component/value/SearchBlockListComponent.java': '83fecd83be6f887b1daaf69a849802a14a1ac71d2bec22d039877e3a303faec4',
    'gg/vape/ui/click/component/value/StringMapEntryComponent.java': '79b49b711b5d06c4c6fc6fc1c5734a99d5db1133ef2f4b52e9552c30549375f5',
    'gg/vape/ui/click/component/value/StringMapEntryRemoveHandler.java': 'a0d7835d9181c067f9a9e1b185e9e10a5e7ef65abda17f180a05a72694c2b045',
    'gg/vape/ui/click/component/value/StringMapValueComponent.java': '6f8f97307df5d4b0d135c5e9806e668ab3e9aeb3438b2e88e39cb53c8b4d0e1b',
    'gg/vape/ui/click/component/value/StringValueTextInputComponent.java': '95b16cb4e1661e99e13d14a12fecbb4cd5d5682a0d963012b988fc7f960cc30b',
    'gg/vape/ui/click/component/value/ValueComponentFactory.java': '2caccc746fd6855e9b2a8cacbcb2a20d6d335c8187a113a583b3ee7332a6d765',
    'gg/vape/ui/click/frame/CloseableFrameHeaderComponent.java': '21c7e55cccf62b23431d8126a496f3caedeb6c3b8e5e4ebcd72f1ba65a68393d',
    'gg/vape/ui/click/frame/FrameComponent.java': '9bf5abc42c7cc4e46c691575d7ffe6562da3156934b4a0ea6e6a30c286f621cb',
    'gg/vape/ui/click/frame/FrameStackManager.java': 'd42a28d42642a3e670043197dd4898c48164e8d288cb649bdd635be6e070b20f',
    'gg/vape/ui/click/frame/FrameHeaderMainLayerClickHandler.java': '8edb5eb311878db1f2705118189dfb7b5ad26cb542d84cf122debe2a54fe897d',
    'gg/vape/ui/click/frame/FrameToolbarComponent.java': '13193a5a3d3ed1f817a98d392a4b3c71254c2a54eb1bfc828a46575a0715b372',
    'gg/vape/ui/click/frame/OutlinedFrameBase.java': 'd10336b9b6576d8bd2da0a52e44075a11e1717344f99263ae1f4da8ee928f0ac',
    'gg/vape/ui/click/frame/impl/ModuleCategoryFrame.java': '65825d0ff682fa59a235814f3729b44d0a7495690aa95349566588c67b1bab15',
    'gg/vape/ui/click/frame/impl/ModuleCategoryFrameHeader.java': '75b5db42fe86c3445d23e495422ca10586891e2e0f8a4fcf35f219e320ae9c00',
    'gg/vape/ui/click/frame/impl/ModuleSearchFrame.java': '917564e24223a7dfe42e8de936dc4b8ea4e8dee4c4622deab7916e7944605fe0',
    'gg/vape/ui/click/frame/impl/ModuleSearchFrameHeader.java': 'a9e9f2e200971ceaea32f67f572af3759100bbbb5e7746e6301e47bd715d8d27',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableActionRow.java': '7965aedd36c516fbf50e09c7f82d1bfb304c51214b80123a32725d2ed28daf22',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.java': '7c242dcb631952beab9d2c6f0b904f9f8e7266f035a93b27f045db2a54a9add4',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.java': 'c6c9629d50af624474278ed1b210772ada2625ae1d8fd2ee0b843eec1e2fa39e',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableLayout.java': 'b1b94a22e76adfeb2731ccbffa0f06291508881d2076c429ad94b5130db20c82',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame.java': '5178d23e26d6ecc417fc01007f58589b20f5bf22c8d04d4d0eba94bf12836147',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleHeader.java': 'a2c789354d3e913c308e8db4da3c157813f0d2ad2466c26222af0c9d6af54aa7',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIconRenderer.java': '8eda4476543862be4f52d845f26a2a5721a2c7762ea0588b61e1d189f3cbd27a',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIcons.java': '1dd030261b5606ee857b6bffc18e0bd609e44e918c2603c68f69339c9e4f8389',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelFrame.java': 'f2c4d05384e0a89ebc8c7fa46e48140fe3b41ca20326df8b7735386149668788',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelHeader.java': '414865e740e1aaffeabf8570e2ee1174425858c2fb1a2a5e09967f7b3c4fac80',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.java': '1c35c84d27708a94d89943e89445480330f2f7638845a382a5970798a78e9aff',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableRenderScope.java': '57b23cbd78148781ac4af9891fde02947cce1bfff74c5f1087e80ebba4f029cb',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableReturnFrame.java': '8b7038283031eeca629843740a79fac9394b26ef9c2764c55c41b1a04f5dabcf',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearch.java': '799348a042ecb95044e4bf321b51000e1ab7cc839a7165fd2f05965ce9318332',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearchFrame.java': '075849600fbfef4be4ac1bcecf547529b9e74a3a702eabbf661612b31da58090',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSettingsFrame.java': 'ca1c19d34950697c5a78f275fdce7a6242da1afbb82bb8e6909c03dfc6f40f93',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableToolChromeFrame.java': 'f27efaa1fb8f4a255810cfd0d9b841bc3a873edda544b713cb0dd09d1e7878d1',
    'gg/vape/ui/click/frame/impl/main/ClickGuiFrameManager.java': 'bc6b768e834df00adc6fd483222f8818be58448f5f489f2d924fced58df44286',
    'gg/vape/ui/click/frame/impl/main/ClickGuiProfilesPage.java': '017e8314b34b7896c5cfe71e73f4984213ac55ae5b171e26493d959181161a1c',
    'gg/vape/ui/click/frame/impl/online/OnlineConnectionBackdropFrame.java': 'f7b10d8ee9cffad49646775cef5d2d1035bcea9bb3b94d89cb5d964d28953e1a',
    'gg/vape/ui/click/frame/impl/profile/ProfileCreateNameInputComponent.java': '0b17ea0932a2c2bd9313531b463863f610f2f2008db983fc020bf082f970b53a',
    'gg/vape/ui/click/frame/impl/profile/ProfileCreatePanelComponent.java': '7d40dff94caaac75fdd045a286c43b7c341b16099487a45337a4a4f36b5f9e57',
    'gg/vape/ui/click/frame/impl/profile/ProfileCreateSubmitNameInputComponent.java': 'df55e96e82f5dd9e9ae4c592902dcf681f415889f0a393486cd2e027b19ba1b2',
    'gg/vape/ui/click/frame/impl/profile/ProfileListEntryComponent.java': '114530d251313d80bbd0038dbacedead74e932d195b7ef758155bb59193acda2',
    'gg/vape/ui/click/frame/impl/profile/ProfileListEntryOpenButtonComponent.java': 'a5f1fd29acf7ba278aea45f354b96a0ac8f69fbd5ec72c877c07dffb0acb2b21',
    'gg/vape/ui/click/frame/impl/profile/ProfileListEntryOpenSettingsClickHandler.java': '3d0d154eda33aeabdf6df059d79a2ad275044e15cecf8d13af01ae3c2a1c5445',
    'gg/vape/ui/click/frame/impl/profile/ProfileModuleSnapshotListComponent.java': 'f6675c5cc69cfe60484f8d97ae68e81f700be3f9e3c51f4d20d804b3b28941f0',
    'gg/vape/ui/click/frame/impl/profile/ProfileModuleSnapshotRowComponent.java': '22bcffc4f3c66fb06e6254dcc7cd78adbe6cd4728c9a6beff5ed324cfc64d4fb',
    'gg/vape/ui/click/frame/impl/profile/ProfilePublishEditorPanel.java': 'ea59877c6e7e486c6d7a17df93177930ac8b004441e19bab1f1f18ed7c554b9b',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotApplyBarComponent.java': 'bcff9858533ec1b2faf81189d063e714265f3570d3d3ca9af673b79fcc435728',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotFrame.java': '7a921d44402f47874d5b6a1f76c58f7f3be9df0e8ba78bcff8dcebadeb2605fa',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotGuiBuilder.java': '2fe5eef2281d3b0b886d42be354b368a63296486198ce049a78da6f133b7b829',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotModuleDetailsPanel.java': '9822c30c611f13e5a53a3c39808711e3b0159a79a4af5bc973f5c1a1df50116a',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotModuleListPanel.java': 'fe6151eec1d74c3d6da5fd250adb6fc965b650dde1d1d1bee7bc462d4633e966',
    'gg/vape/ui/click/frame/impl/profile/ProfilesSettingsFrame.java': 'a7fca19c99ac78f3f84bff1c422f5ec20600f7724d17085e352704da8ae600d2',
    'gg/vape/ui/click/frame/impl/profile/PublicProfileOwnerDetailsPanel.java': '668b61e95f9d123a5c4dabadf8fd409c53787093ec94e12059b45f049b79519f',
    'gg/vape/ui/click/frame/impl/profile/PublicProfileSnapshotPanelBase.java': '7a5856d1dc485a9d04406a65b07371b6c2c332c106485070657dd1be0d9c0b50',
    'gg/vape/ui/click/frame/impl/profile/PublicProfilesFrame.java': '73e4c7d2d2b29a6ca53084b97b6e4373bea5bdf8611e6c3d8c8f96f19e3a0d2d',
    'gg/vape/ui/click/layout/ComponentLayout.java': '279a706d64df5a0a9e94a8361fb64b14eea747816fd16d91923c07e1711cef1d',
    'gg/vape/ui/font/FontOption.java': 'd323a3306e2596a0612b38bd3db4e8716e5178603f98a2dc57f20daeb02eb941',
    'gg/vape/ui/unmap/SearchBlock.java': '93c5689ea772c35a587217e4f98fe4fb6803093bd66f2c8d4201a2a68df234f9',
    'gg/vape/unmap/Bendable.java': 'a6a539c7407fac2ca19de5d726f7049d0ea664becd8da2c2f0ae96f9c25e9de3',
    'gg/vape/unmap/ColorUtil.java': '061bfe8423bba663685689fa9b56b1f757da1cc6aefaeb237ae1f9d792cb1d7c',
    'gg/vape/unmap/ItemLimitData.java': 'b8189143683d420a0f5eb7a3aa148c3b50afcdfbf3564301b04b5b453196d450',
    'gg/vape/unmap/ModeSelection.java': 'b9f9e7688b0b22ad22d3aa6dff2e9e4be760a77cbe1385afb86e2db74e66c9c5',
    'gg/vape/utils/ThreadBoundExecutor.java': 'a2274edf80aba5c51dd8eefb61e19b6850c7aea221f0e6ea18535dfe287fac60',
    'gg/vape/utils/processors/SearchProcessor.java': '5c56e04d99638c1b792e4ae11a68d07bc06a8851b01bff87b7a08bc18f62d0ab',
    'gg/vape/utils/processors/SearchResultIndex.java': '36034fa4b16747487a6e39773bef017cb483d165ed824149c7fc511e6d1df0c2',
    'gg/vape/utils/processors/SearchScanCursor.java': '2681d1941baa725b2601cfb49296e72c4d26797fa10c428e87ae99750fa4a13b',
    'gg/vape/utils/render/BlurCaptureGeometry.java': 'afae03b3c1df9a530250e44d7fd8fabe7d620a6659852848906e468e74bf8da6',
    'gg/vape/utils/render/BlurRegionRenderer.java': 'b6cc6e0d6a5d0a092ae3dcabe4cecebfddec8b4baf0c16f64612487f4d7671b6',
    'gg/vape/utils/render/ImageRenderer.java': '250bd12af00a33fabb997f117d70796b708dc39d15623064733df4caeea69fd6',
    'gg/vape/utils/render/Post117EntityModelFramebufferRenderer.java': 'eec3216e7d49db7c46083782630d557a3f7e7898d4ec43b629776968129ca66c',
    'gg/vape/utils/render/Post117ItemIconFramebufferRenderer.java': '01b961c78dbacde083cdf7ca777ab225ea0b96f4e49af1c754f5ffd21fe14b2d',
    'gg/vape/utils/render/RenderBatchBuffer.java': '5ae6c2235446bfcc976e99cacfd03f2c76010350e1e9b8ab14033197c1c0b3e2',
    'gg/vape/utils/render/RenderUtil.java': 'bc01b189ca3b5210148a225635678a4315d1fde246addae826642d7d0b003ce5',
    'gg/vape/utils/render/OverlayOpacity.java': 'b439402948d0668c44eab264e4efe10833d4fefda2139a6bc954fbcc8556196f',
    'gg/vape/utils/render/WorldOverlayGlState.java': '6cda41432aec210105e9046ff95a004e174936ff93b88823c7a28eac8d8995c4',
    'gg/vape/value/BindValue.java': 'f921ba964560a1e960dcc27ca99ffa7450fa61e7a5ff9f11302ac1fd552f4a20',
    'gg/vape/value/ColorValue.java': '184be31dc5789ba616a21e5f4de9c433a809e7b36ddeb8bcbf870b3414722265',
    'gg/vape/value/EntityTargetFilterValue.java': 'f322decbb1dc38bc60c9ff8a6eb89c6a5c34aa3758929a98f92eebf54990a37c',
    'gg/vape/value/LimitValue.java': '3e9b26f9b9b82173a68a9d829b6cdab11b34cd1fcdae185599fe3d246b05105d',
    'gg/vape/value/ListValue.java': 'c4fe4ba034ab55e1bd85739fe14bb62114c313cfe07351b2c2f56f28cd67061e',
    'gg/vape/value/ModeValue.java': '7affba5c300cd8516ba4a2450f40b8672970340a3592ce9d8cceb5feac6adc0b',
    'gg/vape/value/NumberValue.java': '6af63da764ed9c31c61afc615866cc94a6dd72dd5214e344d1982d970a4b5a36',
    'gg/vape/value/OptionalLimitEntry.java': '54c65aa2a07b74d4f8b62443aa2467aff4d02d1437a2c2bf2f0891ad26a78d2f',
    'gg/vape/value/OptionalLimitValue.java': '19466af5d97a1fb79d7463abab80fd61416a533c6fe8c224816724f8f99c4e33',
    'gg/vape/value/RandomClickDelayValue.java': 'f7dd45157a9ab0645b60c8ade06c0794ef86c8ecfcdacd662bae1c59dd0b70d7',
    'gg/vape/value/RandomValue.java': 'db1e26486f531500ec83b1a67f6e0c4078e90ab24731fb0f755261ec623e32f3',
    'gg/vape/value/StringMapValue.java': 'a3ca88865de78a89e71ec86415659fc3f1436413163071371162822e91525176',
    'gg/vape/value/StringValue.java': 'c3d4db1c47cdd946ec3c72989a647bd875f6ab931bc157931738730be3d601cb',
    'gg/vape/value/Value.java': 'f0769af26c0f0203c7d2dea071f19b5d4963223c65e0ee491586006eaeef5ef8',
    'gg/vape/value/ValueCondition.java': '957f1b4ddc83495b2ba0671d2ee014b625674c10608e2097f982345ff1b307df',
    'gg/vape/value/ValueSnapshot.java': '3c9214fbfdcb64a7db21c7f6c9a5d75000af4c6d97edd50ddd1342e965a58bb8',
    'gg/vape/mapping/PacketEvidenceMappingTask.java': '7b328c9883da2b5fea214590f9f1cc41156bbd16b76b94b5b03f8edfe0b211b3',
    'gg/vape/module/render/packet/PacketEvidenceCapture.java': 'ae3c395390efd3e5edbea4e77d69f0357c46611c7af71bf8b864a1e8111e1ca9',
}
JAVA_ADDITIONS = {
    'gg/vape/mapping/FreecamSodiumMappingTask.java',
    'gg/vape/mapping/FreecamCameraStateMappingTask.java',
    'gg/vape/mapping/FreecamOptionsMappingTask.java',
    'gg/vape/mapping/FreecamTerrainGraphMappingTask.java',
    'gg/vape/mapping/FreecamTerrainInjection.java',
    'gg/vape/module/render/camera/FreecamTerrainHooks.java',
    'gg/vape/input/AttackClickContext.java',
    'gg/vape/mapping/AttackClickCallExprEditor.java',
    'gg/vape/module/combat/crystalaura/CrystalCycleDelay.java',
    'gg/vape/module/combat/CombatSwapCoordinator.java',
    'gg/vape/reflect/MinecraftRuntimeGuard.java',
    'gg/vape/module/render/BaseFinder.java',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer.java',
    'gg/vape/wrapper/impl/LoadedBlockEntitySnapshot.java',
    'gg/vape/module/combat/aimassist/SimpleAimMath.java',
    'gg/vape/brand/InevitableBrand.java',
    'gg/vape/brand/InevitablePaths.java',
    'gg/vape/config/ProfileDataRetention.java',
    'gg/vape/module/combat/automace/AimSelectionRules.java',
    'gg/vape/module/combat/automace/AutoMaceAttackGate.java',
    'gg/vape/module/render/spawnerfinder/SpawnerNameMatcher.java',
    'gg/vape/module/render/storage/StorageClusterFilter.java',
    'gg/vape/rotation/RotationMath.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableActionRow.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableLayout.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleHeader.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIconRenderer.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIcons.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelFrame.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelHeader.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableRenderScope.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableReturnFrame.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearch.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearchFrame.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSettingsFrame.java',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableToolChromeFrame.java',
    'gg/vape/utils/processors/SearchResultIndex.java',
    'gg/vape/utils/processors/SearchScanCursor.java',
    'gg/vape/utils/render/BlurCaptureGeometry.java',
    'gg/vape/utils/render/OverlayOpacity.java',
    'gg/vape/utils/render/WorldOverlayGlState.java',
    'gg/vape/mapping/PacketEvidenceMappingTask.java',
    'gg/vape/module/render/packet/PacketEvidenceCapture.java',
}
JAVA_ADDED_CLASSES = {
    'gg/vape/mapping/FreecamSodiumMappingTask.class',
    'gg/vape/mapping/FreecamCameraStateMappingTask.class',
    'gg/vape/mapping/FreecamOptionsMappingTask.class',
    'gg/vape/mapping/FreecamTerrainGraphMappingTask.class',
    'gg/vape/mapping/FreecamTerrainInjection.class',
    'gg/vape/mapping/FreecamTerrainInjection$1.class',
    'gg/vape/module/render/camera/FreecamTerrainHooks.class',
    'gg/vape/module/combat/KnockbackDelay$1.class',
    'gg/vape/module/combat/KnockbackDelay$HeldBatch.class',
    'gg/vape/module/combat/KnockbackDelay$HeldPacket.class',
    'gg/vape/input/AttackClickContext$Frame.class',
    'gg/vape/input/AttackClickContext.class',
    'gg/vape/input/AttackKeyController$ObservedConsumption.class',
    'gg/vape/input/AttackKeyController$TrackedClick.class',
    'gg/vape/mapping/AttackClickCallExprEditor.class',
    'gg/vape/module/combat/CombatSwapCoordinator.class',
    'gg/vape/module/combat/crystalaura/CrystalCycleDelay.class',
    'gg/vape/reflect/MinecraftRuntimeGuard$1.class',
    'gg/vape/reflect/MinecraftRuntimeGuard$Version.class',
    'gg/vape/reflect/MinecraftRuntimeGuard.class',
    'gg/vape/module/render/BaseFinder.class',
    'gg/vape/module/render/BaseFinder$1.class',
    'gg/vape/module/render/BaseFinder$ScanStats.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$1.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$Bucket.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$Cell.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$Evidence.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$Kind.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer$Potential.class',
    'gg/vape/module/render/basefinder/BaseEvidenceScorer.class',
    'gg/vape/wrapper/impl/LoadedBlockEntitySnapshot.class',
    'gg/vape/wrapper/impl/LoadedBlockEntitySnapshot$1.class',
    'gg/vape/wrapper/impl/LoadedBlockEntitySnapshot$Snapshot.class',
    'gg/vape/module/combat/aimassist/SimpleAimMath.class',
    'gg/vape/brand/InevitableBrand.class',
    'gg/vape/brand/InevitablePaths.class',
    'gg/vape/config/ProfileDataRetention.class',
    'gg/vape/module/combat/AutoMace$AimSelection.class',
    'gg/vape/module/combat/automace/AimSelectionRules.class',
    'gg/vape/module/combat/automace/AutoMaceAttackGate.class',
    'gg/vape/module/render/SpawnerFinder$1.class',
    'gg/vape/module/render/SpawnerFinder$Target.class',
    'gg/vape/module/render/StorageESP$1.class',
    'gg/vape/module/render/StorageESP$Target.class',
    'gg/vape/module/render/spawnerfinder/SpawnerNameMatcher.class',
    'gg/vape/module/render/storage/StorageClusterFilter$1.class',
    'gg/vape/module/render/storage/StorageClusterFilter$Cell.class',
    'gg/vape/module/render/storage/StorageClusterFilter$Position.class',
    'gg/vape/module/render/storage/StorageClusterFilter.class',
    'gg/vape/rotation/RotationMath$StepQuantizer.class',
    'gg/vape/rotation/RotationMath$TargetPredictor.class',
    'gg/vape/rotation/RotationMath.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableActionRow$1.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableActionRow.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableLayout.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame$1.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleHeader.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIconRenderer.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIcons.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelFrame$Kind.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelFrame.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelHeader.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableRenderScope$1.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableRenderScope.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableReturnFrame.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearch.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSearchFrame.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableSettingsFrame.class',
    'gg/vape/ui/click/frame/impl/inevitable/InevitableToolChromeFrame.class',
    'gg/vape/ui/click/frame/impl/profile/ProfileSnapshotGuiBuilder$1.class',
    'gg/vape/utils/processors/SearchResultIndex$1.class',
    'gg/vape/utils/processors/SearchResultIndex$Entry.class',
    'gg/vape/utils/processors/SearchResultIndex$Position.class',
    'gg/vape/utils/processors/SearchResultIndex.class',
    'gg/vape/utils/processors/SearchScanCursor.class',
    'gg/vape/utils/render/BlurCaptureGeometry.class',
    'gg/vape/utils/render/OverlayOpacity.class',
    'gg/vape/utils/render/WorldOverlayGlState.class',
    'gg/vape/mapping/PacketEvidenceMappingTask.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$1.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$Adapter.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$ChunkEntries.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$Entry.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$LimitReached.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture$Type.class',
    'gg/vape/module/render/packet/PacketEvidenceCapture.class',
}
ENHANCED_MODULE_SOURCES = {
    name for name in APPROVED_ENHANCEMENTS
    if name.startswith("gg/vape/module/") and name not in JAVA_ADDITIONS
}
MODULE_EXCEPTIONS = set()

# All other native files, including the reflective-loader implementation and
# bridge, must match the baseline. Reviewed translations and loader integrity
# changes are pinned by content; binary assets are compared byte-for-byte.
APPROVED_NATIVE = {
    'native/CMakeLists.txt': '411a588d82ef81f6d24284abe9809166f5aceab7928e324dd2a820aa37093bb6',
    'native/brand_version.h.in': '3eebd1f90ec98b677b50128897c475faaad44b258dcc8e05f35952f76a2912c2',
    'native/client_data_path.h': '25aa95db3da49eb37eeb97ec33e26131d7e2fad7810ef8258051e1f66b2f79be',
    'native/dllmain.c': 'ab09419af2aa502121724b26705850575e2bcf44d76162e560e65050c65aecad',
    'native/inevitable.ico': '9e5f617081b410ae3d54354ad9881a71379a26fbdcaf8c7d32eec6fa82c38887',
    'native/injector.c': '5d70b219a8cca5bcc9939e6f58847228400222f8f7cdead99c943a221eb95256',
    'native/injector_icon.rc': '982fd9b2ed1a3183940ce59da18fa8c2dd3a43a10ede11820917568c5aa8b314',
    'native/loader_gui/assets/logo.png': 'e39462748839a9556e55ad6a9bd8814e5974c95bbdd1b756034287e494e2aeba',
    'native/loader_gui/controller_model.cpp': '3628f9457926b935cea6313330c4db6eafeb272be74afd5e71d80970d954ea61',
    'native/loader_gui/controller_model.h': 'b125b3a8a174685686502e01586771e6e3f8bf201c8633a31c0e9cedeac37789',
    'native/loader_gui/controller_ui.cpp': 'f852f4f94d82f60e427c606dcfe6c7c0745695cd807d677700f7045bf3b742d9',
    'native/loader_gui/embedded_dll_materializer.cpp': 'c470d3497cd4dd38c2e5f688c2e8eebefdc7773131eee6b42f31d6487c2705c7',
    'native/loader_gui/embedded_dll_materializer.h': '61b6dbe7d36f68e7e4b454f984cd08ba3a369226ea650b21027f97e328f30d9e',
    'native/loader_gui/embedded_resource_integrity.h': 'f05b3c7e458e647768b15cade70e6ffb7e8cc03a582df6b046cd236e3ae80385',
    'native/loader_gui/icon.rc': 'f83fed0bf2fd439873b2436181060726667bba384b48d0144a7ffcccc574ccec',
    'native/loader_gui/injection_coordinator.cpp': '84730e2706766f716648072eb8e5153e9c0af7e851edfe5c877af6483f120494',
    'native/loader_gui/loader_language.cpp': '2ab4680092e008f9f547e9960a0f0c738c9dda7631f0a812b51617322c9e823a',
    'native/loader_gui/loader_language.h': '06ec241e8626d994baeba1a5b54f723baa8fc7f27bb13b46ca5c0b0e73d8b2f7',
    'native/loader_gui/loader_strings.cpp': 'ce8b5c771354381bf54b3beb4133d414eef001c5549025802ca7e6640826fe71',
    'native/loader_gui/loader_strings.h': '60c3e2f4f4ac7ad18c0686179863b355be22a461b99277a8b66c7915a5191652',
    'native/loader_gui/locked_resource_file.h': '962de2b110e7b4350fef1caff4194d78eefff4fe3243c6c8c3a362575bd30583',
    'native/loader_gui/main.cpp': 'c0e53f00ea8ceadc1672a068c833cc7253a1efb302b53225e054621b6cfa9b86',
    'native/safe_file_materialization.c': 'db608a9b7fec00024ddf7d322e8842fab059bec5a28f3b18186dd1047c8f3bc0',
    'native/safe_file_materialization.h': 'bb9a84dda8d1a25afaae878ce1b2e605e13983d3c3297ae4d9cc3f5ea18bed7b',
    'native/tests/client_data_path_test.c': '23eba784649fd618f88c949180031c9dabd12135d24f478c4fd77a1b38596e40',
    'native/tests/embedded_dll_materializer_test.cpp': '007015ad9066f5004ce351c01ba676d7e936c82f41037e5a10c933ec780c3dfa',
    'native/tests/embedded_resource_integrity_test.cpp': '614d4692e7cb85b1c4a712b88a3e9b0401627caa15e2e76b93c2ef04498bc2b8',
    'native/tests/loader_language_test.cpp': 'b21e9c690c90d9618ad0bc8b936b91fe6b67ef40cf40e7c8c22419fa4859d741',
    'native/tests/loader_strings_test.cpp': '0d60fd78fda307e493b703997203d92633194fa9d4d246f45481690cce048de0',
    'native/tests/locked_resource_file_test.cpp': '61da7589b3249cfa5d608773291de2ff42a8e1cd6bb9964d927929f6420dca5d',
    'native/tests/materializer_fixture.rc': 'e5039e8de87d856490b1bcd4c23f5011a604d090982b21713e0aec229ce9bbfd',
    'native/tests/safe_file_materialization_test.cpp': '2330079c724d0a50778f85e3916a203db485ae5b655dae2f6ac0b90840620383',
    'native/loader_gui/assets.rc': '4260f2d6669e415a933372d19097b75db0259e3b9fa2c2d6197811bdd8c641bc',
    'native/loader_gui/controller_ui.h': '0901fa1423d3c1bf41ba3ab2a7b05fb9aae0ff51af88bd9c1c0339d11c5d8354',
    'native/loader_gui/resource_ids.h': 'faeb55523199a1ba68a52d8be48c9ffdf70567bacf392661f9eef709dabc60c0',
    'native/loader_gui/assets/eclipse-background.jpg': 'e8726346998eafde1fc9f43abe23bb1ec9723d553e42cfecd18e0830dab29236',
    'native/loader_gui/assets/inevitable-wordmark.png': 'ebdbc43747aed6efc27af3767261e0c7479865cfa06e5211ed86cad6904746e0',
    'native/loader_gui/launcher_preferences.h': '17fb42b61c5fd9ba57bb1593f7de0c43b53b686d98e42754c27072f7ae8e4273',
    'native/loader_gui/launcher_layout.h': '9ea586079ce440bee3fe984540adcd18cfebf5db12168221de3a8900ef281ed7',
    'native/tests/launcher_layout_test.cpp': 'b799492418dec8118d2b2eb67483dd149ac9f35554410516385d24461e5715c6',
    'native/tests/launcher_render_test.cpp': '67f85d09c2e15e0894511a6482328c33af027fc570e58659649e7044af5fcb09',
}
NATIVE_ADDITIONS = {
    'native/brand_version.h.in',
    'native/client_data_path.h',
    'native/inevitable.ico',
    'native/loader_gui/embedded_dll_materializer.cpp',
    'native/loader_gui/embedded_dll_materializer.h',
    'native/loader_gui/embedded_resource_integrity.h',
    'native/loader_gui/loader_language.cpp',
    'native/loader_gui/loader_language.h',
    'native/loader_gui/locked_resource_file.h',
    'native/safe_file_materialization.c',
    'native/safe_file_materialization.h',
    'native/tests/client_data_path_test.c',
    'native/tests/embedded_dll_materializer_test.cpp',
    'native/tests/embedded_resource_integrity_test.cpp',
    'native/tests/loader_language_test.cpp',
    'native/tests/locked_resource_file_test.cpp',
    'native/tests/materializer_fixture.rc',
    'native/tests/safe_file_materialization_test.cpp',
    'native/loader_gui/assets/eclipse-background.jpg',
    'native/loader_gui/assets/inevitable-wordmark.png',
    'native/loader_gui/launcher_preferences.h',
    'native/loader_gui/launcher_layout.h',
    'native/tests/launcher_layout_test.cpp',
    'native/tests/launcher_render_test.cpp',
}
APPROVED_RESOURCES = {
    'src/main/resources/META-INF/inevitable-version.properties': '0b18bfe6233ecc75ee56c427950754509cb0827c2b810b893b08c75c5dd26eac',
    'src/main/resources/resources/chinese.properties.txt': '6944cf232204cbcf0be9c437082b9f54d0b1cfd264b3f7c9b9df3c980f58ade4',
    'src/main/resources/resources/english.properties.txt': '6cc2d3e49e241a0c3370d7d945a9a7f17f01a53a5b8668259e7150895f767ea3',
    'src/main/resources/resources/french.properties.txt': 'cc0fbdb77513a4e4323d8be002840dbbfb6fce4772592c7f337ea19174c20a71',
    'src/main/resources/resources/textures/inevitable-module-icons.png': 'fbc2eb513e40b1a3763e4a7764ad61bc212b2b3ec87100e6940b691c623dc8ba',
    'src/main/resources/resources/textures/inevitable-wordmark.png': '15d674fb74d602499d43325321d4659e36ba04d4d1b9f31b4d8805d12d402923',
    'src/main/resources/resources/textures/v4.png': '5e612cd45fd657b4ebfadd752ea9219b4e9cd32456cff3707c06878a7846c4f9',
    'src/main/resources/resources/textures/vapelogo.png': '6121c4c831eb27fe572b8791f9192de6e54e7075f17bd9a59eff85ee6badbde8',
}
NATIVE_DELETIONS = {
    'native/vape-v4.21.ico': 'cd857a1b00744675357b7fc4d889e7a0845920d2fae0111ece9b475e193df3a2',
}
RESOURCE_ADDITIONS = {
    'src/main/resources/resources/textures/inevitable-module-icons.png',
    'src/main/resources/resources/textures/inevitable-wordmark.png',
    'src/main/resources/META-INF/inevitable-version.properties',
}
TEXT_SUFFIXES = {
    ".c", ".cpp", ".h", ".cmake", ".in", ".rc", ".manifest", ".txt",
    ".json", ".csv", ".srg", ".map", ".frag", ".vert", ".properties",
}


class ParityError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise ParityError(message)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def replace_once(text, old, new, description):
    require(text.count(old) == 1, "Expected exactly one " + description)
    return text.replace(old, new, 1)


def module_original_form(name, data):
    """Reverse just the documented module localization edits."""
    text = data.decode("utf-8")
    if name.endswith("/none/ClientSettings.java"):
        text = replace_once(
            text,
            '(String)"Language", (ModeSelection)FontSelector.j, (ModeSelection[])new ModeSelection[]{FontSelector.j, FontSelector.c}',
            '(String)"Language", (ModeSelection)FontSelector.c, (ModeSelection[])new ModeSelection[]{FontSelector.j, FontSelector.c}',
            "GUI Language default",
        )
    return text.encode("utf-8")


def file_map(directory, suffix):
    return {p.relative_to(directory).as_posix(): p for p in directory.rglob("*" + suffix) if p.is_file()}


def audit_sources(reference, current):
    ref_root = reference / "src/main/java"
    cur_root = current / "src/main/java"
    ref_files, cur_files = file_map(ref_root, ".java"), file_map(cur_root, ".java")
    require(ref_files and cur_files, "Java source trees are missing")
    require(not (ref_files.keys() & JAVA_ADDITIONS), "An expected addition exists in the baseline")
    require(ref_files.keys() | JAVA_ADDITIONS == cur_files.keys(), "Java source inventory changed")
    approved = {**APPROVED_SOURCES, **APPROVED_ENHANCEMENTS}
    require(not (set(APPROVED_SOURCES) & set(APPROVED_ENHANCEMENTS)), "Overlapping review categories")
    require(ENHANCED_MODULE_SOURCES <= set(APPROVED_ENHANCEMENTS), "Unreviewed module enhancement")
    changed = set()
    module_count = 0
    for name, cur_path in cur_files.items():
        # Windows checkouts may use CRLF; compare canonical source text.
        before = ref_files[name].read_bytes().replace(b"\r\n", b"\n") if name in ref_files else None
        after = cur_path.read_bytes().replace(b"\r\n", b"\n")
        if name.startswith("gg/vape/module/"):
            module_count += 1
            if name in MODULE_EXCEPTIONS:
                require(module_original_form(name, after) == before,
                        "Unapproved logic change in localized module source " + name)
            elif name not in ENHANCED_MODULE_SOURCES and name not in JAVA_ADDITIONS:
                require(before == after, "Unexpected module source change: " + name)
        if before != after:
            changed.add(name)
            require(name in approved, "Unexpected Java source change: " + name)
            require(sha256(after) == approved[name], "Unreviewed change in " + name)
    require(changed == set(approved), "The reviewed source-change set differs")
    require(module_count > 0, "No module sources found")
    return len(ref_files), module_count, len(changed)


def audit_tree(reference, current, directory, approved, additions, excluded_names=(), deletions=None):
    deletions = deletions or {}
    def collect(root):
        folder = root / directory
        require(folder.is_dir(), "Missing directory: " + str(folder))
        return {p.relative_to(root).as_posix(): p for p in folder.rglob("*")
                if p.is_file() and p.name not in excluded_names}

    before, after = collect(reference), collect(current)
    require(not (before.keys() & additions), directory + " addition already exists in baseline")
    require(set(deletions) <= before.keys(), directory + " deletion missing from baseline")
    require((before.keys() - deletions.keys()) | additions == after.keys(),
            directory + " inventory changed; missing=" + str(sorted(before.keys() - after.keys() - deletions.keys())[:12])
            + ", added=" + str(sorted(after.keys() - before.keys() - additions)[:12]))
    for name, digest in deletions.items():
        data = before[name].read_bytes()
        if before[name].suffix in TEXT_SUFFIXES:
            data = data.replace(b"\r\n", b"\n")
        require(sha256(data) == digest, "Retired baseline file differs: " + name)
    changes = set()
    for name, path in after.items():
        data = path.read_bytes()
        original = before[name].read_bytes() if name in before else None
        # Checkouts on Windows may convert text to CRLF. Do not alter binary assets.
        if path.suffix in TEXT_SUFFIXES or path.name == ".gitignore":
            data = data.replace(b"\r\n", b"\n")
            if original is not None:
                original = original.replace(b"\r\n", b"\n")
        if data != original:
            changes.add(name)
            require(name in approved, "Unreviewed change in " + name)
            require(sha256(data) == approved[name], "Unreviewed content in " + name)
    require(changes == set(approved), directory + " reviewed-change set differs")
    return len(before), len(changes) + len(deletions)


def verify_baseline_checkout(path):
    def git(*args):
        result = subprocess.run(["git", "-C", str(path.resolve()), *args],
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                encoding="utf-8", errors="replace", check=False)
        require(result.returncode == 0, "Cannot verify baseline checkout: " + result.stderr.strip())
        return result.stdout.strip()

    require(git("rev-parse", "HEAD") == BASE_COMMIT, "Baseline checkout is not the pinned commit")
    status = git("status", "--porcelain", "--untracked-files=all", "--",
                 "src/main/java", "src/main/resources", "native")
    require(not status, "Baseline source or resources have local changes: " + status[:500])


def unpack(fmt, data, offset):
    size = struct.calcsize(fmt)
    require(offset >= 0 and offset + size <= len(data), "Truncated PE image")
    return struct.unpack_from(fmt, data, offset)


def pe_resource(image, resource_id):
    """Read one numeric RT_RCDATA resource from a PE32/PE32+ file safely."""
    require(image[:2] == b"MZ", "Missing DOS header")
    nt = unpack("<I", image, 0x3C)[0]
    require(image[nt:nt + 4] == b"PE\0\0", "Missing PE header")
    sections = unpack("<H", image, nt + 6)[0]
    optional_size = unpack("<H", image, nt + 20)[0]
    optional = nt + 24
    magic = unpack("<H", image, optional)[0]
    require(magic in (0x10B, 0x20B), "Unsupported PE optional header")
    data_directory = optional + (96 if magic == 0x10B else 112)
    require(data_directory + 24 <= optional + optional_size, "Missing resource directory")
    resource_rva, resource_size = unpack("<II", image, data_directory + 16)
    require(resource_rva and resource_size, "PE image has no resources")
    table = optional + optional_size
    section_ranges = []
    for index in range(sections):
        off = table + index * 40
        virtual_size, va, raw_size, raw_offset = unpack("<IIII", image, off + 8)
        section_ranges.append((va, virtual_size, raw_size, raw_offset))

    def offset_for(rva, size):
        for va, _virtual_size, raw_size, raw_offset in section_ranges:
            if va <= rva and rva - va + size <= raw_size:
                result = raw_offset + rva - va
                require(result + size <= len(image), "PE resource exceeds file")
                return result
        raise ParityError("PE resource RVA is outside file-backed sections")

    def entries(relative):
        off = offset_for(resource_rva + relative, 16)
        named, numbered = unpack("<HH", image, off + 12)
        count = named + numbered
        require(count <= 65535, "Too many PE resource entries")
        offset_for(resource_rva + relative, 16 + count * 8)
        return [unpack("<II", image, off + 16 + i * 8) for i in range(count)]

    def numeric_entry(relative, desired):
        matches = [entry for entry in entries(relative)
                   if not entry[0] & 0x80000000 and entry[0] == desired]
        require(len(matches) == 1, "Missing or duplicate PE resource " + str(desired))
        return matches[0][1]

    type_dir = numeric_entry(0, 10)  # RT_RCDATA
    require(type_dir & 0x80000000, "Invalid PE resource type directory")
    name_dir = numeric_entry(type_dir & 0x7FFFFFFF, resource_id)
    require(name_dir & 0x80000000, "Invalid PE resource name directory")
    languages = entries(name_dir & 0x7FFFFFFF)
    require(languages, "PE resource has no language")
    data_rel = languages[0][1]
    require(not data_rel & 0x80000000, "Unexpected PE resource directory nesting")
    data_entry = offset_for(resource_rva + data_rel, 16)
    data_rva, size = unpack("<II", image, data_entry)
    require(data_rva and size, "Empty PE resource")
    data_offset = offset_for(data_rva, size)
    return image[data_offset:data_offset + size]


def zip_hashes(data, predicate):
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        names = [name for name in archive.namelist() if predicate(name)]
        require(len(names) == len(set(names)), "Duplicate entries in JAR")
        return {name: sha256(archive.read(name)) for name in names}


def same_inventory(left, right, description):
    missing = sorted(left.keys() - right.keys())
    added = sorted(right.keys() - left.keys())
    require(not missing and not added,
            description + " inventory changed; missing=" + str(missing[:12]) + ", added=" + str(added[:12]))


def module_class(name):
    return name.startswith("gg/vape/module/") and name.endswith(".class")


def own_class(name):
    return (name.startswith("gg/vape/") or name.startswith("func/")) and name.endswith(".class")


def approved_class(name):
    for source in set(APPROVED_SOURCES) | set(APPROVED_ENHANCEMENTS):
        stem = source[:-5]
        if name == stem + ".class" or name.startswith(stem + "$"):
            return True
    return False


APPROVED_PRODUCT_RESOURCE_CHANGES = {
    'resources/textures/v4.png': '5e612cd45fd657b4ebfadd752ea9219b4e9cd32456cff3707c06878a7846c4f9',
    'resources/textures/vapelogo.png': '6121c4c831eb27fe572b8791f9192de6e54e7075f17bd9a59eff85ee6badbde8',
}
APPROVED_PRODUCT_RESOURCE_ADDITIONS = {
    'resources/textures/inevitable-module-icons.png': 'fbc2eb513e40b1a3763e4a7764ad61bc212b2b3ec87100e6940b691c623dc8ba',
    'resources/textures/inevitable-wordmark.png': '15d674fb74d602499d43325321d4659e36ba04d4d1b9f31b4d8805d12d402923',
}


def product_resource(name):
    return (not name.endswith("/")
            and name.startswith(("mappings/", "resources/", "liquidbounce/"))
            and name not in {"resources/english.properties.txt", "resources/chinese.properties.txt",
                             "resources/french.properties.txt"})


def audit_embedded_resources(current_jar, embedded_jar):
    nonclass = lambda name: not name.endswith("/") and not name.endswith(".class")
    current = zip_hashes(current_jar, nonclass)
    embedded = zip_hashes(embedded_jar, nonclass)
    same_inventory(current, embedded, "Embedded non-class resource")
    changes = sorted(name for name in current if current[name] != embedded[name])
    require(not changes, "Obfuscation changed embedded resources: " + str(changes[:20]))
    return len(current)


def inspect_unrecognized_release_layout(data, ref_modules):
    """Describe an original JAR whose module names do not match our build.

    Referenced names are diagnostic strings, not proof the corresponding class
    or behavior is present. In particular, an obfuscator may retain old names
    in constant pools even when it changes the actual class entry paths.
    """
    expected = {name[:-6] for name in ref_modules}
    references = set()
    roots = Counter()
    example = None
    pattern = re.compile(rb"gg/vape/module/[A-Za-z0-9_$/]+")
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        names = [entry for entry in archive.namelist() if entry.endswith(".class")]
        require(names and len(names) == len(set(names)), "Original JAR has no classes or duplicate classes")
        for name in names:
            roots[name.split("/", 1)[0]] += 1
            raw = archive.read(name)
            found = {match.decode("ascii") for match in pattern.findall(raw)} & expected
            if found and example is None:
                example = name + " references " + ", ".join(sorted(found)[:3])
            references.update(found)
    return {
        "classes": len(names),
        "roots": ", ".join(f"{name}: {count}" for name, count in roots.most_common(6)),
        "referenced_module_names": len(references),
        "example": example,
    }


def audit_jars(reference_jar, english_jar, release_jar):
    ref_modules = zip_hashes(reference_jar, module_class)
    eng_modules = zip_hashes(english_jar, module_class)
    release_modules = zip_hashes(release_jar, module_class)
    require(ref_modules, "Baseline module class inventory missing")
    require(eng_modules, "English module class inventory missing")
    added_modules = {name for name in JAVA_ADDED_CLASSES if module_class(name)}
    require(not (ref_modules.keys() & added_modules), "An expected added module class exists in the baseline")
    require(ref_modules.keys() | added_modules == eng_modules.keys(),
            "English module class inventory changed; missing=" + str(sorted(ref_modules.keys() - eng_modules.keys())[:12])
            + ", added=" + str(sorted(eng_modules.keys() - ref_modules.keys() - added_modules)[:12]))
    release_layout = None
    if release_modules:
        same_inventory(release_modules, ref_modules, "Original release module class")
    else:
        release_layout = inspect_unrecognized_release_layout(release_jar, ref_modules)
    module_changes = sorted(name for name in ref_modules if ref_modules[name] != eng_modules[name])
    required_modules = {name[:-5] + ".class" for name in MODULE_EXCEPTIONS | ENHANCED_MODULE_SOURCES}
    allowed_modules = {name for name in ref_modules if approved_class(name)}
    require(required_modules <= set(module_changes) <= allowed_modules,
            "Unexpected module class changes: " + str(module_changes))

    ref_classes = zip_hashes(reference_jar, own_class)
    eng_classes = zip_hashes(english_jar, own_class)
    require(not (ref_classes.keys() & JAVA_ADDED_CLASSES), "An expected added class exists in the baseline")
    require(ref_classes.keys() | JAVA_ADDED_CLASSES == eng_classes.keys(),
            "Owned class inventory changed; missing=" + str(sorted(ref_classes.keys() - eng_classes.keys())[:12])
            + ", added=" + str(sorted(eng_classes.keys() - ref_classes.keys() - JAVA_ADDED_CLASSES)[:12]))
    extra = sorted(name for name in ref_classes
                   if ref_classes[name] != eng_classes[name] and not approved_class(name))
    require(not extra, "Unexpected changed supporting classes: " + str(extra[:20]))

    ref_resources = zip_hashes(reference_jar, product_resource)
    eng_resources = zip_hashes(english_jar, product_resource)
    additions = set(APPROVED_PRODUCT_RESOURCE_ADDITIONS)
    require(not (ref_resources.keys() & additions), "A reviewed product resource addition exists in the baseline")
    require(ref_resources.keys() | additions == eng_resources.keys(),
            "Product resource inventory changed; missing=" + str(sorted(ref_resources.keys() - eng_resources.keys())[:12])
            + ", added=" + str(sorted(eng_resources.keys() - ref_resources.keys() - additions)[:12]))
    resource_changes = {name for name in ref_resources if ref_resources[name] != eng_resources[name]}
    require(resource_changes == set(APPROVED_PRODUCT_RESOURCE_CHANGES),
            "Unexpected or missing reviewed resource changes: " + str(sorted(resource_changes)))
    for name, digest in {**APPROVED_PRODUCT_RESOURCE_CHANGES, **APPROVED_PRODUCT_RESOURCE_ADDITIONS}.items():
        require(eng_resources[name] == digest, "Unreviewed compiled resource: " + name)

    release_differences = (sorted(name for name in release_modules
                                  if release_modules[name] != ref_modules[name])
                           if release_modules else None)
    return {
        "module_classes": len(ref_modules),
        "matching_module_classes": len(ref_modules) - len(module_changes),
        "module_changes": module_changes,
        "own_classes": len(ref_classes),
        "resources": len(ref_resources),
        "release_differences": release_differences,
        "release_english_matches": (sum(release_modules[name] == eng_modules[name] for name in release_modules)
                                    if release_modules else None),
        "release_layout": release_layout,
    }


def emit_notice(title, text):
    print("::notice title=" + title + "::" + text.replace("%", "%25").replace("\n", "%0A"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline-source", type=Path, required=True)
    parser.add_argument("--current-source", type=Path, required=True)
    parser.add_argument("--baseline-jar", type=Path, required=True)
    parser.add_argument("--current-jar", type=Path, required=True)
    parser.add_argument("--embedded-jar", type=Path,
                        help="Expected embedded JAR (may be the randomized current build)")
    parser.add_argument("--original-exe", type=Path, required=True)
    parser.add_argument("--original-jar-output", type=Path,
                        help="Optional temporary output for further offline inspection; do not distribute")
    parser.add_argument("--current-exe", type=Path, required=True)
    parser.add_argument("--current-dll", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()

    verify_baseline_checkout(args.baseline_source)
    source_count, module_source_count, changed_sources = audit_sources(args.baseline_source, args.current_source)
    native_count, native_changes = audit_tree(args.baseline_source, args.current_source,
                                              "native", APPROVED_NATIVE, NATIVE_ADDITIONS,
                                              ("README.md", "README_EN.md"), NATIVE_DELETIONS)
    resource_count, resource_changes = audit_tree(args.baseline_source, args.current_source,
                                                  "src/main/resources", APPROVED_RESOURCES, RESOURCE_ADDITIONS)
    original = args.original_exe.read_bytes()
    require(sha256(original) == ORIGINAL_SHA256, "Original EXE SHA-256 does not match the supplied hash")
    release_dll = pe_resource(original, 422)
    release_jar = pe_resource(release_dll, 421)
    if args.original_jar_output:
        args.original_jar_output.parent.mkdir(parents=True, exist_ok=True)
        args.original_jar_output.write_bytes(release_jar)

    current_jar = args.current_jar.read_bytes()
    embedded_jar = args.embedded_jar.read_bytes() if args.embedded_jar else current_jar
    current_exe = args.current_exe.read_bytes()
    embedded_dll = pe_resource(current_exe, 422)
    require(embedded_dll == args.current_dll.read_bytes(), "External DLL differs from embedded DLL")
    require(pe_resource(embedded_dll, 421) == embedded_jar, "EXE does not embed the expected Java payload")
    embedded_resource_count = audit_embedded_resources(current_jar, embedded_jar)
    stats = audit_jars(args.baseline_jar.read_bytes(), current_jar, release_jar)

    lines = [
        "InevitableClient build: module parity audit against the recovered 4.21.58 baseline",
        "",
        "Baseline source commit: " + BASE_COMMIT,
        "Original release EXE SHA-256 verified: " + ORIGINAL_SHA256,
        "InevitableClient EXE SHA-256: " + sha256(current_exe),
        "InevitableClient DLL SHA-256: " + sha256(embedded_dll),
        "InevitableClient source-build Java payload SHA-256: " + sha256(current_jar),
        "InevitableClient embedded Java payload SHA-256: " + sha256(embedded_jar),
        f"Java baseline sources: {source_count}; module sources: {module_source_count}; reviewed changes/additions: {changed_sources}.",
        f"Module sources: {len(MODULE_EXCEPTIONS)} reviewed localization edits and {len(ENHANCED_MODULE_SOURCES)} reviewed behavioral changes, plus pinned additions; all others match baseline.",
        "Reviewed source changes are pinned by complete source hashes.",
        "Behavioral improvements intentionally differ from the baseline; they require runtime testing.",
        f"Native files: {native_count} baseline files; {native_changes} reviewed localization/integrity/build/test changes or additions.",
        f"Resource files: {resource_count} baseline files; {resource_changes} reviewed translation, artwork or version changes.",
        f"Same-toolchain builds: {stats['matching_module_classes']}/{stats['module_classes']} module class files are byte-identical.",
        "Differing baseline module classes (reviewed localization and behavioral changes):",
        *("  " + name for name in stats["module_changes"]),
        f"Owned class inventory: {stats['own_classes']} baseline files plus {len(JAVA_ADDED_CLASSES)} reviewed additions; no unreviewed class differences.",
        f"Non-language product resources ({stats['resources']} files) match except for pinned artwork changes.",
        f"Embedded payload has the same {embedded_resource_count} non-class resources as the InevitableClient source build.",
        "Native loading changes are pinned above; the EXE and optional DLL embed the expected JAR. This audit does not establish safety.",
    ]
    if stats["release_layout"] is None:
        official_matches = stats["module_classes"] - len(stats["release_differences"])
        lines += [
            f"Original release vs same-source baseline: {official_matches}/{stats['module_classes']} module class files byte-identical.",
            f"Original release vs InevitableClient build: {stats['release_english_matches']}/{stats['module_classes']} module class files byte-identical.",
        ]
        if stats["release_differences"]:
            lines += ["Original-release differences (possibly compiler/build differences; not runtime-tested):"]
            lines += ["  " + name for name in stats["release_differences"]]
    else:
        layout = stats["release_layout"]
        lines += [
            "Original release path-based module comparison: INCONCLUSIVE (class paths differ).",
            f"Original JAR has {layout['classes']} classes; most frequent package roots: {layout['roots']}.",
            f"Its class data references {layout['referenced_module_names']} baseline module-class names;",
            "references are not proof of class inventory or equivalent behavior.",
        ]
        if layout["example"]:
            lines.append("Original class data example: " + layout["example"])
    lines += [
        "",
        "Scope: static source, class and resource checks only. Module behavior has not been",
        "tested inside Minecraft; this report is not a guarantee of runtime equivalence.",
        "",
    ]
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(lines), encoding="utf-8")
    for line in lines:
        print(line)
    emit_notice("Module source review", f"{module_source_count} module source files checked; {len(MODULE_EXCEPTIONS)} localization edits and {len(ENHANCED_MODULE_SOURCES)} reviewed behavioral changes, plus pinned additions.")
    emit_notice("Module class comparison", f"{stats['matching_module_classes']}/{stats['module_classes']} module class files byte-identical in same-toolchain builds; reviewed enhancements intentionally differ.")
    if stats["release_layout"] is None:
        emit_notice("Original release comparison", f"Original EXE hash verified; {official_matches}/{stats['module_classes']} module class files match the baseline build, and {stats['release_english_matches']}/{stats['module_classes']} match the InevitableClient build byte-for-byte.")
    else:
        layout = stats["release_layout"]
        message = (f"Original EXE hash verified; path-based comparison requires class-name normalization: "
                   f"{layout['classes']} class files, roots {layout['roots']}, "
                   f"{layout['referenced_module_names']} baseline module names referenced in class data.")
        emit_notice("Original release layout", message)
        if layout["example"]:
            emit_notice("Original class layout example", layout["example"])
    emit_notice("Runtime test limitation", "Static parity checks passed; module behavior was not tested in Minecraft.")


if __name__ == "__main__":
    try:
        main()
    except (ParityError, OSError, zipfile.BadZipFile, UnicodeError) as error:
        print("PARITY CHECK FAILED: " + str(error), file=sys.stderr)
        print("::error title=Module parity check::" + str(error).replace("%", "%25").replace("\n", "%0A"))
        sys.exit(1)
