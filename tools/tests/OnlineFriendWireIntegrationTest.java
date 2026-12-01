import gg.vape.service.store.FileStore;
import gg.vape.service.zeus.ZeusServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.UUID;

/** Raw protocol over two real local sockets, with the real server and file store. */
public final class OnlineFriendWireIntegrationTest {
    private static int checks;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private static void varint(DataOutputStream out,int n)throws IOException {while((n & ~127)!=0){out.writeByte((n & 127)|128);n>>>=7;}out.writeByte(n);}
    private static int varint(DataInputStream in)throws IOException {int n=0;for(int i=0;i<5;i++){int b=in.readUnsignedByte();n|=(b&127)<<(7*i);if((b&128)==0)return n;}throw new IOException("varint");}
    private static void uuid(DataOutputStream out,UUID id)throws IOException {out.writeLong(id.getMostSignificantBits());out.writeLong(id.getLeastSignificantBits());}
    private static UUID uuid(DataInputStream in)throws IOException {return new UUID(in.readLong(),in.readLong());}
    private static void str(DataOutputStream out,String s)throws IOException {byte[] b=s.getBytes(StandardCharsets.UTF_8);varint(out,b.length);out.write(b);}
    private static String str(DataInputStream in)throws IOException {int n=varint(in);byte[] b=new byte[n];in.readFully(b);return new String(b,StandardCharsets.UTF_8);}
    @FunctionalInterface private interface Writer {void write(DataOutputStream out)throws IOException;}
    private static final class Frame {final int id;final byte[] bytes;Frame(int i,byte[] b){id=i;bytes=b;}}
    private static final class Client implements AutoCloseable {
        final Socket socket; final DataInputStream in; final DataOutputStream out; final Deque<Frame> backlog=new ArrayDeque<Frame>();
        Client(int port,String token,String name)throws Exception {
            socket=new Socket("127.0.0.1",port);socket.setSoTimeout(5000);in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
            UUID hello=UUID.randomUUID();send(1,o->{uuid(o,hello);varint(o,10);});DataInputStream handshake=await(2);
            check(hello.equals(uuid(handshake)) && varint(handshake)==0,"protocol handshake succeeds");
            UUID auth=UUID.randomUUID();send(2,o->{uuid(o,auth);str(o,token);uuid(o,UUID.randomUUID());str(o,name);});DataInputStream reply=await(3);
            check(auth.equals(uuid(reply)) && varint(reply)==1,"real service authenticates account");
        }
        void send(int id,Writer writer)throws IOException {ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream payload=new DataOutputStream(bytes);varint(payload,id);writer.write(payload);payload.flush();byte[] b=bytes.toByteArray();varint(out,b.length);out.write(b);out.flush();}
        DataInputStream await(int expected)throws IOException {
            for(Iterator<Frame> it=backlog.iterator();it.hasNext();){Frame f=it.next();if(f.id==expected){it.remove();return new DataInputStream(new ByteArrayInputStream(f.bytes));}}
            for(int i=0;i<40;i++){int size=varint(in);byte[] bytes=new byte[size];in.readFully(bytes);DataInputStream frame=new DataInputStream(new ByteArrayInputStream(bytes));int id=varint(frame);byte[] rest=new byte[frame.available()];frame.readFully(rest);if(id==expected)return new DataInputStream(new ByteArrayInputStream(rest));backlog.add(new Frame(id,rest));}
            throw new IOException("packet not received: "+expected);
        }
        long invite(String name)throws Exception {UUID id=UUID.randomUUID();send(5,o->{uuid(o,id);str(o,name);});DataInputStream r=await(10);check(id.equals(uuid(r)) && varint(r)==0,"invite is acknowledged");return r.readLong();}
        int update(long request,boolean accept)throws Exception {UUID id=UUID.randomUUID();send(6,o->{uuid(o,id);o.writeLong(request);o.writeBoolean(accept);});DataInputStream r=await(11);check(id.equals(uuid(r)) && r.readLong()==request,"update is correlated to the request");return varint(r);}
        boolean delete(long otherId,String name)throws Exception {UUID id=UUID.randomUUID();send(4,o->{uuid(o,id);o.writeLong(otherId);str(o,name);});DataInputStream r=await(5);check(id.equals(uuid(r)),"friend deletion is correlated");return r.readBoolean();}
        int[] list()throws Exception {UUID id=UUID.randomUUID();send(3,o->uuid(o,id));DataInputStream r=await(3);check(id.equals(uuid(r)),"friend-list response is correlated");int friends=r.readInt();for(int i=0;i<friends;i++){r.readLong();str(r);uuid(r);str(r);r.readBoolean();varint(r);if(r.readBoolean())str(r);}int incoming=r.readInt();for(int i=0;i<incoming;i++)readRequest(r);int outgoing=r.readInt();for(int i=0;i<outgoing;i++)readRequest(r);return new int[]{friends,incoming,outgoing};}
        public void close()throws IOException {socket.close();}
    }
    private static long readRequest(DataInputStream in)throws IOException {long request=in.readLong();in.readLong();str(in);in.readLong();str(in);return request;}
    public static void main(String[] args)throws Exception {
        FileStore store=new FileStore(Paths.get(args[0]));
        FileStore.LoaderLoginResult alice=store.loginByUsername("Alice"),bob=store.loginByUsername("Bob");
        long aliceId=alice.account().userId,bobId=bob.account().userId;
        try(ZeusServer server=new ZeusServer("127.0.0.1",0,store)){
            server.start();
            try(Client a=new Client(server.port(),alice.token(),"AliceMC");Client b=new Client(server.port(),bob.token(),"BobMC")){
                long first=a.invite("bob");check(readRequest(b.await(8))==first,"recipient receives live incoming invitation");
                check(a.list()[2]==1 && b.list()[1]==1,"pending request appears for both sides");
                check(a.update(first,true)==2,"sender cannot accept their own request");
                check(a.update(first,false)==1,"sender can cancel outgoing request");
                check(b.await(9).readLong()==first,"recipient receives cancellation event");
                int[] afterA=a.list(),afterB=b.list();check(afterA[2]==0 && afterB[1]==0,"cancel removes both pending views");
                long second=a.invite("Bob");check(readRequest(b.await(8))==second,"second invite delivered");
                check(b.update(second,true)==0,"recipient accepts invitation");
                check(a.await(9).readLong()==second,"sender receives request removal after acceptance");
                DataInputStream friend=a.await(4);check(friend.readLong()==bobId && "Bob".equals(str(friend)),"sender receives new friend model");
                int[] finalA=a.list(),finalB=b.list();check(finalA[0]==1 && finalB[0]==1 && finalA[2]==0 && finalB[1]==0,"both accounts see accepted friend and no pending request");
                FileStore reloaded=new FileStore(Paths.get(args[0]));
                check(reloaded.areFriends(aliceId,bobId) && reloaded.areFriends(bobId,aliceId),"accepted friendship is persisted for both accounts");
                check(a.delete(bobId,"Bob"),"friend can be removed by either participant");
                DataInputStream removed=b.await(6);check(removed.readLong()==aliceId && "Alice".equals(str(removed)),"other participant receives removal event");
                check(a.list()[0]==0 && b.list()[0]==0,"friend removal updates both lists");
            }
        }
        FileStore reloaded=new FileStore(Paths.get(args[0]));
        check(!reloaded.areFriends(aliceId,bobId) && !reloaded.areFriends(bobId,aliceId),"friend deletion survives service restart");
        System.out.println("Online friends: "+checks+" real loopback TCP/store assertions passed (shared deployment not tested)");
    }
}
