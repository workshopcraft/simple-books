package com.workshopcraft.simplebooks.fabric;

import com.workshopcraft.simplebooks.SimpleBooks;
import com.workshopcraft.simplebooks.client.UnlockClient;
import com.workshopcraft.simplebooks.UnlockWatchPacket;
import com.workshopcraft.simplebooks.UnlockSyncPacket;
import com.workshopcraft.simplebooks.UnlockAdminPacket;
import com.workshopcraft.simplebooks.client.BookRegistry;
import com.workshopcraft.simplebooks.client.BookStandRenderer;
import com.workshopcraft.simplebooks.client.HandInBoxRenderer;
import com.workshopcraft.simplebooks.client.SimpleBooksClient;
import com.workshopcraft.simplebooks.quest.QuestActionPacket;
import com.workshopcraft.simplebooks.quest.QuestClientStore;
import com.workshopcraft.simplebooks.quest.QuestDefsPacket;
import com.workshopcraft.simplebooks.quest.QuestSyncPacket;
import com.workshopcraft.simplebooks.quest.QuestLangPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import com.workshopcraft.simplebooks.registry.SimpleBooksContent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//? if >=26.4 {
/*import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
//?}
import net.minecraft.server.packs.PackType;
//? if >=26.1 {
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
//?} else {
/*import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.Identifier;
*///?}

public class SimpleBooksFabricClient implements ClientModInitializer {
    //? if >=26.4 {
    /*private static <T extends net.minecraft.world.level.block.entity.BlockEntity, S extends net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState> net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<net.minecraft.world.level.block.entity.BlockEntity, net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState> be(net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<T, S> p) {
        @SuppressWarnings("unchecked")
        var r = (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<net.minecraft.world.level.block.entity.BlockEntity, net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState>) (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<?, ?>) p;
        return r;
    }
    *///?}
    //? if >=26.4 {
    /*private static boolean mergeFailed;

    private static void mergeClientCommands(net.minecraft.client.Minecraft mc) {
        if (mergeFailed || mc.getConnection() == null) return;
        Object box = mc.getConnection().commandSuggestions();
        if (box == null) return;
        try {
            java.lang.reflect.Field f = box.getClass().getSuperclass().getDeclaredField("dispatcher");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            com.mojang.brigadier.tree.RootCommandNode<Object> root = ((com.mojang.brigadier.CommandDispatcher<Object>) f.get(box)).getRoot();
            com.mojang.brigadier.tree.CommandNode<Object> target = root.getChild("simplebooks");
            com.mojang.brigadier.tree.CommandNode<Object> client = cast(SimpleBooksClient.<Object>command().build());
            if (target == null) {
                root.addChild(client);
                return;
            }
            for (com.mojang.brigadier.tree.CommandNode<Object> child : client.getChildren()) {
                if (target.getChild(child.getName()) == null) target.addChild(child);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            mergeFailed = true;
            SimpleBooks.LOG.warn("Could not add client /simplebooks to the suggestion tree", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static com.mojang.brigadier.tree.CommandNode<Object> cast(com.mojang.brigadier.tree.CommandNode<?> n) {
        return (com.mojang.brigadier.tree.CommandNode<Object>) n;
    }
    *///?}

    @Override
    public void onInitializeClient() {
        SimpleBooksClient.init();
        //? if >=26.1 {
        SimpleBooks.toServer = ClientPlayNetworking::send;
        SimpleBooks.toServerAction = ClientPlayNetworking::send;
        SimpleBooks.toServerEdit = ClientPlayNetworking::send;
        SimpleBooks.toServerWatch = ClientPlayNetworking::send;
        SimpleBooks.toServerUnlockAdmin = ClientPlayNetworking::send;
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(BookRegistry.ID, new BookRegistry());
        //?} else if >=1.20.5 {
        /*SimpleBooks.toServer = ClientPlayNetworking::send;
        SimpleBooks.toServerAction = ClientPlayNetworking::send;
        SimpleBooks.toServerEdit = ClientPlayNetworking::send;
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Books());
        *///?} else {
        /*SimpleBooks.toServer = p -> {
            net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
            p.write(buf);
            ClientPlayNetworking.send(com.workshopcraft.simplebooks.PageTurn.ID, buf);
        };
        SimpleBooks.toServerAction = p -> {
            net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
            p.write(buf);
            ClientPlayNetworking.send(QuestActionPacket.ID, buf);
        };
        SimpleBooks.toServerWatch = p -> {
            net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
            p.write(buf);
            ClientPlayNetworking.send(UnlockWatchPacket.ID, buf);
        };
        SimpleBooks.toServerUnlockAdmin = p -> {
            net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
            p.write(buf);
            ClientPlayNetworking.send(UnlockAdminPacket.ID, buf);
        };
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Books());
        *///?}
        //? if >=1.20.5 {
        ClientPlayNetworking.registerGlobalReceiver(QuestDefsPacket.TYPE, (payload, ctx) -> payload.handle());
        ClientPlayNetworking.registerGlobalReceiver(QuestSyncPacket.TYPE, (payload, ctx) -> payload.handle());
        ClientPlayNetworking.registerGlobalReceiver(QuestLangPacket.TYPE, (payload, ctx) -> payload.handle());
        ClientPlayNetworking.registerGlobalReceiver(UnlockSyncPacket.TYPE, (payload, ctx) -> payload.handle());
        //?} else {
        /*ClientPlayNetworking.registerGlobalReceiver(QuestDefsPacket.ID, (client, handler, buf, sender) -> QuestDefsPacket.read(buf).handle());
        ClientPlayNetworking.registerGlobalReceiver(QuestSyncPacket.ID, (client, handler, buf, sender) -> {
            QuestSyncPacket p = QuestSyncPacket.read(buf);
            client.execute(p::handle);
        });
        ClientPlayNetworking.registerGlobalReceiver(QuestLangPacket.ID, (client, handler, buf, sender) -> {
            QuestLangPacket p = QuestLangPacket.read(buf);
            client.execute(p::handle);
        });
        ClientPlayNetworking.registerGlobalReceiver(UnlockSyncPacket.ID, (client, handler, buf, sender) -> {
            UnlockSyncPacket p = UnlockSyncPacket.read(buf);
            client.execute(p::handle);
        });
        *///?}
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(UnlockClient::sendWatch));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> QuestClientStore.clear());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(SimpleBooksClient.command()));
        //? if >=26.4 {
        /*// Fabric copies client commands into the suggestion tree, but when the server already has a
        // /simplebooks node (unlocks) brigadier merges into it and Fabric then adds the client children
        // to the discarded copy. Add the missing children to the real node instead.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> mergeClientCommands(mc));
        *///?}
        //? if >=26.4 {
        /*// 26.4 renderers live in client registries, keyed by the block entity type id
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, SimpleBooks.id("book_stand"), be(BookStandRenderer::new));
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, SimpleBooks.id("hand_in_box"), be(HandInBoxRenderer::new));
        *///?} else {
        BlockEntityRendererRegistry.register(SimpleBooksContent.STAND_ENTITY, BookStandRenderer::new);
        BlockEntityRendererRegistry.register(SimpleBooksContent.HAND_IN_BOX_ENTITY, HandInBoxRenderer::new);
        //?}
    }

    //? if <26.1 {
    /*static class Books extends BookRegistry implements IdentifiableResourceReloadListener {
        @Override
        public Identifier getFabricId() {
            return ID;
        }
    }
    *///?}
}
