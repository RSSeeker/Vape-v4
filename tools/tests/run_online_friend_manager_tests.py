#!/usr/bin/env python3
"""Exercise production friend-request state and offline handling with doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile
ROOT=Path(__file__).resolve().parents[2]
STUBS={
 "org/jetbrains/annotations/Nullable.java":"package org.jetbrains.annotations; public @interface Nullable {}",
 "org/jetbrains/annotations/UnmodifiableView.java":"package org.jetbrains.annotations; public @interface UnmodifiableView {}",
 "io/netty/channel/Channel.java":"package io.netty.channel; public class Channel {public boolean active=true;public boolean isActive(){return active;}}",
 "gg/vape/friend/OnlineFriend.java":"package gg.vape.friend; public class OnlineFriend {private final long id;public OnlineFriend(long i){id=i;}public String getDisplayName(){return \"User\"+id;}public boolean equals(Object o){return o instanceof OnlineFriend && ((OnlineFriend)o).id==id;}public int hashCode(){return (int)id;}}",
 "gg/vape/friend/FriendRequest.java":"package gg.vape.friend; public class FriendRequest {private final long id;private final OnlineFriend friend;public FriendRequest(long i,OnlineFriend f){id=i;friend=f;}public long getId(){return id;}public OnlineFriend getFriend(){return friend;}}",
 "gg/vape/friend/IncomingFriendRequest.java":"package gg.vape.friend; public class IncomingFriendRequest extends FriendRequest {public IncomingFriendRequest(long i,OnlineFriend f){super(i,f);}}",
 "gg/vape/friend/OutgoingFriendRequest.java":"package gg.vape.friend; public class OutgoingFriendRequest extends FriendRequest {public OutgoingFriendRequest(long i,OnlineFriend f){super(i,f);}}",
 "gg/vape/Vape.java":"package gg.vape; public class Vape {public static final Vape INSTANCE=new Vape();public static int failures;public static void logThrowable(Throwable t){failures++;}public Notifications getNotificationManager(){return new Notifications();}public static class Notifications {public void show(String a,String b,Object c,long d){}}}",
 "gg/vape/protocol/ZeusClient.java":"package gg.vape.protocol; public class ZeusClient {}",
 "gg/vape/notification/NotificationText.java":"package gg.vape.notification; public class NotificationText {public static String localize(String s){return s;}}",
 "gg/vape/notification/NotificationType.java":"package gg.vape.notification; public enum NotificationType {FRIENDS_NEW_REQUEST}",
 "gg/vape/ui/notification/NotificationType.java":"package gg.vape.ui.notification; public enum NotificationType {WARNING,FRIENDINVITESENT}",
 "gg/vape/ui/notification/NotificationMessage.java":"package gg.vape.ui.notification; public class NotificationMessage {public NotificationMessage(NotificationType t,String s){}}",
 "gg/vape/friend/ui/OnlineFriendUiHelper.java":"package gg.vape.friend.ui; import gg.vape.ui.notification.*; public class OnlineFriendUiHelper {public static int warnings;public static void showNotification(NotificationType t,String s){warnings++;}public static void showNotification(NotificationMessage n){}}",
 "gg/vape/friend/ui/FriendRequestListPanel.java":"package gg.vape.friend.ui; import java.util.*;import gg.vape.friend.*;public class FriendRequestListPanel {public final Set<FriendRequest> rows=new HashSet<FriendRequest>();public Thread lastThread;public void synchronizeRequests(Set<FriendRequest> r){lastThread=Thread.currentThread();rows.clear();rows.addAll(r);}}",
 "gg/vape/friend/ui/OnlineFriendsFrame.java":"package gg.vape.friend.ui; public class OnlineFriendsFrame {public final Panel panel=new Panel();public Panel getFriendRequestsPanel(){return panel;}public static class Panel {public final FriendRequestListPanel list=new FriendRequestListPanel();public FriendRequestListPanel getRequestListPanel(){return list;}}}",
 "gg/vape/module/none/ClientSettings.java":"package gg.vape.module.none; import gg.vape.friend.ui.OnlineFriendsFrame; import java.util.concurrent.*; public class ClientSettings {public static final OnlineFriendsFrame frame=new OnlineFriendsFrame();public static final UiExecutor UI_EXECUTOR=new UiExecutor();public static <T> T getFrame(Class<T> c){return c.cast(frame);}public static class UiExecutor {private final ConcurrentLinkedQueue<Runnable> tasks=new ConcurrentLinkedQueue<Runnable>();public void execute(Runnable r){tasks.add(r);}public void runPending(){Runnable r;while((r=tasks.poll())!=null)r.run();}}}",
 "gg/vape/manager/client/OnlineConnectionState.java":"package gg.vape.manager.client; public enum OnlineConnectionState {ONLINE,OFFLINE}",
 "gg/vape/manager/client/OnlineConnectionManager.java":"package gg.vape.manager.client; public class OnlineConnectionManager {public static final OnlineConnectionManager INSTANCE=new OnlineConnectionManager();public OnlineConnectionState state=OnlineConnectionState.ONLINE;public OnlineConnectionState getConnectionState(){return state;}public Timer getFriendRequestNotificationTimer(){return new Timer();}public static class Timer {public boolean hasTimeElapsed(long n){return false;}}}",
 "gg/vape/protocol/packet/FriendRequestUpdateResponsePacket.java":"package gg.vape.protocol.packet; public class FriendRequestUpdateResponsePacket {private final FriendRequestUpdateStatus s;public FriendRequestUpdateResponsePacket(FriendRequestUpdateStatus s){this.s=s;}public FriendRequestUpdateStatus getStatus(){return s;}}",
 "gg/vape/protocol/packet/FriendRequestResponsePacket.java":"package gg.vape.protocol.packet; public class FriendRequestResponsePacket {public FriendRequestResponseStatus getStatus(){return FriendRequestResponseStatus.INVALID;}}",
 "gg/vape/protocol/ZeusConnectionManager.java":"""package gg.vape.protocol; import java.util.function.Consumer;import gg.vape.protocol.packet.*;import io.netty.channel.Channel;
 public class ZeusConnectionManager {private static final ZeusConnectionManager M=new ZeusConnectionManager();public static ZeusConnectionManager T(){return M;}public final Client client=new Client();public Client u(){return client;}
 public static class Client {public Channel channel=new Channel();public Consumer<FriendRequestUpdateResponsePacket> callback;public Runnable failure;public int sent;public String username;public Channel D(){return channel;}public void Y(long id,boolean accepted,Consumer<FriendRequestUpdateResponsePacket> c,Runnable f){sent++;callback=c;failure=f;}public void Z(String n,Consumer<FriendRequestResponsePacket> c,Runnable f){username=n;sent++;failure=f;}public void respond(FriendRequestUpdateStatus s){Consumer<FriendRequestUpdateResponsePacket> c=callback;callback=null;failure=null;c.accept(new FriendRequestUpdateResponsePacket(s));}public void fail(){Runnable f=failure;failure=null;callback=null;f.run();}}} """,
}
REAL=["src/main/java/gg/vape/protocol/packet/FriendRequestUpdateStatus.java","src/main/java/gg/vape/protocol/packet/FriendRequestResponseStatus.java","src/main/java/gg/vape/protocol/event/OnlineEvent.java","src/main/java/gg/vape/protocol/event/OnlineEventDispatcher.java","src/main/java/gg/vape/friend/FriendRequestManager.java","src/main/java/gg/vape/friend/FriendRequestService.java","tools/tests/OnlineFriendManagerTest.java"]
def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument("--javac",default="javac");p.add_argument("--java",default="java");a=p.parse_args()
 with tempfile.TemporaryDirectory(prefix="vape-request-manager-") as d:
  root=Path(d);classes=root/"classes";classes.mkdir();sources=[]
  for name,content in STUBS.items():
   f=root/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(content,encoding="utf-8");sources.append(str(f))
  sources += [str(ROOT/name) for name in REAL]
  subprocess.run([a.javac,"--release","8","-encoding","UTF-8","-d",str(classes)]+sources,cwd=ROOT,check=True)
  subprocess.run([a.java,"-cp",str(classes),"OnlineFriendManagerTest"],cwd=ROOT,check=True,timeout=20)
if __name__=="__main__":main()
