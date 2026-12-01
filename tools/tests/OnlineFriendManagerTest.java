import gg.vape.friend.*;
import gg.vape.friend.ui.OnlineFriendUiHelper;
import gg.vape.manager.client.*;
import gg.vape.module.none.ClientSettings;
import gg.vape.protocol.ZeusConnectionManager;
import gg.vape.protocol.packet.FriendRequestUpdateStatus;
import gg.vape.protocol.event.OnlineEvent;
import gg.vape.protocol.event.OnlineEventDispatcher;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class OnlineFriendManagerTest {
    private static int checks;
    private static final class TestEvent extends OnlineEvent {TestEvent(){super(null);}}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    public static void main(String[] args)throws Exception {
        FriendRequestManager manager=new FriendRequestManager();
        ZeusConnectionManager.Client client=ZeusConnectionManager.T().u();
        OnlineFriend bob=new OnlineFriend(2);
        IncomingFriendRequest first=new IncomingFriendRequest(10,bob);
        manager.addRequest(first); manager.addRequest(new IncomingFriendRequest(10,new OnlineFriend(2)));
        check(ClientSettings.frame.panel.list.rows.isEmpty(),"network mutations queue UI work");
        ClientSettings.UI_EXECUTOR.runPending();
        check(manager.getAllRequests().size()==1 && ClientSettings.frame.panel.list.rows.size()==1,"duplicate event does not duplicate UI rows");
        check(ClientSettings.frame.panel.list.lastThread==Thread.currentThread(),"request UI updates run on UI thread");
        OnlineConnectionManager.INSTANCE.state=OnlineConnectionState.OFFLINE;
        manager.acceptIncomingRequest(first);
        check(manager.getIncomingRequests().size()==1 && client.sent==0 && OnlineFriendUiHelper.warnings==1,"offline accept keeps request and explains failure");
        FriendRequestService.sendFriendRequest(" Bob ");
        check(client.sent==0 && OnlineFriendUiHelper.warnings==2,"offline send is not silently dropped");
        OnlineConnectionManager.INSTANCE.state=OnlineConnectionState.ONLINE;
        manager.acceptIncomingRequest(first);
        manager.acceptIncomingRequest(first);
        check(manager.getIncomingRequests().size()==1 && client.sent==1,"accept waits for confirmation and suppresses duplicate clicks");
        client.respond(FriendRequestUpdateStatus.UNKNOWN);
        check(manager.getIncomingRequests().size()==1 && OnlineFriendUiHelper.warnings==3,"failed acceptance retains request and warns");
        manager.declineIncomingRequest(first);client.fail();
        check(manager.getIncomingRequests().size()==1 && OnlineFriendUiHelper.warnings==4,"disconnection retains request and reports uncertainty");
        manager.declineIncomingRequest(first);client.respond(FriendRequestUpdateStatus.DECLINED);
        ClientSettings.UI_EXECUTOR.runPending();
        check(manager.getIncomingRequests().isEmpty() && ClientSettings.frame.panel.list.rows.isEmpty(),"confirmed decline removes request and UI row");
        OutgoingFriendRequest old=new OutgoingFriendRequest(20,bob);manager.addRequest(old);manager.cancelOutgoingRequest(old);
        OutgoingFriendRequest newer=new OutgoingFriendRequest(21,bob);manager.addRequest(newer);
        ClientSettings.UI_EXECUTOR.runPending();
        check(ClientSettings.frame.panel.list.rows.size()==1 && manager.hasOutgoingRequest(bob),"replacement updates row without duplication");
        client.respond(FriendRequestUpdateStatus.DECLINED);
        check(manager.getRequestForFriend(bob)==newer,"late response cannot remove a newer request");
        manager.cancelOutgoingRequest(newer);client.respond(FriendRequestUpdateStatus.DECLINED);
        check(!manager.hasOutgoingRequest(bob),"confirmed cancellation removes outgoing request");
        FriendRequestService.sendFriendRequest("  Bob  ");
        check("Bob".equals(client.username),"send normalizes username");
        AtomicReference<Throwable> failure=new AtomicReference<Throwable>();
        Thread writer=new Thread(()->{try{for(int i=0;i<500;i++){IncomingFriendRequest r=new IncomingFriendRequest(100+i,bob);manager.addRequest(r);manager.removeRequest(r);}}catch(Throwable t){failure.set(t);}});
        Thread reader=new Thread(()->{try{for(int i=0;i<500;i++){manager.getAllRequests();manager.getIncomingRequests();manager.getRequestForFriend(bob);}}catch(Throwable t){failure.set(t);}});
        writer.start();reader.start();writer.join();reader.join();
        check(failure.get()==null,"concurrent event and UI reads are safe");
        ClientSettings.UI_EXECUTOR.runPending();
        check(ClientSettings.frame.panel.list.rows.equals(manager.getAllRequests()),"queued stale updates reconcile to current state");
        OnlineEventDispatcher dispatcher=new OnlineEventDispatcher();
        AtomicInteger delivered=new AtomicInteger();
        dispatcher.M(TestEvent.class, event -> {throw new IllegalStateException("fixture");});
        dispatcher.M(TestEvent.class, event -> delivered.incrementAndGet());
        dispatcher.G(new TestEvent());
        check(gg.vape.Vape.failures==1 && delivered.get()==1,"one failing online listener is logged without suppressing the next");
        System.out.println("Online request manager: "+checks+" headless assertions passed");
    }
}
