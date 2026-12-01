import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.vape.Vape;
import gg.vape.friend.ExternalFriend;
import gg.vape.friend.Friend;
import gg.vape.friend.FriendEntry;
import gg.vape.friend.OnlineFriend;
import gg.vape.manager.client.FriendManager;
import java.util.concurrent.atomic.AtomicReference;

public final class LocalFriendIntegrationTest {
    private static int checks;
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
    public static void main(String[] args) throws Exception {
        Vape vape=Vape.INSTANCE; FriendManager manager=new FriendManager(); vape.friends=manager;
        Friend steve=new Friend("Steve", "S"); manager.addFriend(steve);
        check(vape.saves==1 && manager.isFriend("steve"), "adding a friend persists and matches ignoring case");
        steve.setAlias(" Builder ");
        check(vape.saves==2 && "Builder".equals(steve.getAlias()), "alias mutation is persisted");
        steve.setTargeted(false);
        check(vape.saves==3 && !manager.isFriend("Steve"), "target toggle persists and takes effect");
        JsonArray snapshot=manager.toJson();
        check(snapshot.size()==1 && !snapshot.get(0).getAsJsonObject().get("target").getAsBoolean(), "serialized toggle is retained");
        ExternalFriend online=new ExternalFriend(new OnlineFriend("Steve")); manager.addFriend(online);
        check(manager.getFriendsByName("steve").size()==2 && manager.toJson().size()==1, "transient online entries coexist but are not persisted");
        manager.removeFriend(online);
        check(manager.getFriendsByName("Steve").size()==1 && manager.getFriendsByName("Steve").get(0)==steve,
                "removing the online entry does not remove the same-name local friend");
        manager.addFriend(online);
        int before=vape.saves; manager.loadFriends(snapshot);
        check(vape.saves==before && manager.getFriendsByName("Steve").size()==2, "loading replaces only persistent entries without marking dirty");
        Friend restored=(Friend)manager.getFriendsByName("Steve").stream().filter(FriendEntry::isPersistent).findFirst().get();
        check("Builder".equals(restored.getAlias()) && !restored.isTargeted(), "alias and toggle restore from serialized data");
        manager.loadFriends(new JsonArray());
        check(manager.getFriends().size()==1 && manager.getFriends().contains(online), "empty list clears local entries and retains transient online entry");
        JsonArray legacy=new JsonParser().parse("[{\"name\":\"Alex\"},{\"name_2\":\"not base64!\"},{\"name\":\"  \"},false,{\"name\":\"alex\",\"alias\":\"Other\",\"target\":false}]").getAsJsonArray();
        manager.loadFriends(legacy);
        check(manager.getFriendsByName("Alex").size()==1, "malformed and duplicate entries are handled independently");
        Friend alex=(Friend)manager.getFriendsByName("alex").get(0);
        check("Other".equals(alex.getAlias()) && !alex.isTargeted(), "last duplicate restores its preferences");
        manager.loadFriends(new JsonParser().parse("[{\"name\":\"Legacy\"}]").getAsJsonArray());
        Friend legacyFriend=(Friend)manager.getFriendsByName("legacy").get(0);
        check("Legacy".equals(legacyFriend.getAlias()) && legacyFriend.isTargeted(), "legacy missing alias/target defaults to name and enabled");
        before=vape.saves; manager.removeFriend(legacyFriend);
        check(vape.saves==before+1 && manager.getFriendsByName("legacy").isEmpty(), "removal requests a save");
        before=vape.saves; manager.removeFriend(online);
        check(vape.saves==before, "removing transient online friend does not dirty local settings");
        AtomicReference<Throwable> failure=new AtomicReference<Throwable>();
        Thread writer=new Thread(() -> {try {for(int i=0;i<500;i++){Friend f=new Friend("Player"+i,"P");manager.addFriend(f);manager.removeFriend(f);}}catch(Throwable t){failure.set(t);}});
        Thread reader=new Thread(() -> {try {for(int i=0;i<500;i++){manager.toJson();manager.getFriendsByName("Player");}}catch(Throwable t){failure.set(t);}});
        writer.start(); reader.start(); writer.join(); reader.join();
        check(failure.get()==null, "background snapshots and friend-list edits do not throw concurrent modification errors");
        Thread first=new Thread(() -> {for(int i=0;i<100;i++)manager.addFriend(new Friend("SameName","A"));});
        Thread second=new Thread(() -> {for(int i=0;i<100;i++)manager.addFriend(new Friend("samename","B"));});
        first.start();second.start();first.join();second.join();
        check(manager.getFriendsByName("SAMENAME").size()==1, "concurrent additions cannot leave duplicate local friends");
        System.out.println("Local friends: " + checks + " headless assertions passed");
    }
}
