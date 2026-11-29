import com.google.gson.JsonObject;
import gg.vape.Vape;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.extension.ScriptModule;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.module.ModuleComponent;
import gg.vape.ui.click.frame.FrameHeaderComponent;
import gg.vape.ui.click.frame.impl.inevitable.*;
import java.util.*;

/** Controller tests use real grouping/filter/synchronization and fake component trees. */
public final class InevitableModuleControllerTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static List<String> names(InevitableModuleFrame frame){
        List<String> names=new ArrayList<String>();
        for(GuiComponent child:frame.f())if(child instanceof ModuleComponent)names.add(((ModuleComponent)child).getModule().getName());
        return names;
    }
    public static void main(String[] args){
        Mod reach=new Mod(Category.COMBAT,"Reach"), hidden=new Mod(Category.COMBAT,"Hidden"),
            aura=new Mod(Category.WORLD,"KillAura"), sprint=new Mod(Category.WORLD,"Sprint"),
            bridge=new Mod(Category.WORLD,"Bridge"), odd=new Mod(new Category("Network"),"Odd"),
            freelook=new Mod(new Category("None"),"Freelook"), internal=new Mod(new Category("None"),"GUI");
        hidden.visible=false; reach.favorite=true;
        ScriptModule script=new ScriptModule("Speed");
        Vape.INSTANCE.manager.mods.addAll(Arrays.asList(sprint,hidden,reach,aura,bridge,script,odd,freelook,internal));
        InevitableModuleFrame combat=new InevitableModuleFrame(InevitableCategory.COMBAT);
        InevitableModuleFrame movement=new InevitableModuleFrame(InevitableCategory.MOVEMENT);
        InevitableModuleFrame visual=new InevitableModuleFrame(InevitableCategory.VISUAL);
        InevitableModuleFrame world=new InevitableModuleFrame(InevitableCategory.WORLD);
        InevitableModuleFrame ext=new InevitableModuleFrame(InevitableCategory.EXTENSIONS);
        InevitableModuleFrame other=new InevitableModuleFrame(InevitableCategory.OTHER);
        check(names(combat).equals(Arrays.asList("Hidden","KillAura","Reach")),"combat grouped and sorted");
        check(names(movement).equals(Arrays.asList("Sprint")) && names(world).equals(Arrays.asList("Bridge")),"movement and world separated");
        check(names(ext).equals(Arrays.asList("Speed")) && names(other).equals(Arrays.asList("Odd")),"scripts and unknown category remain accessible");
        check(names(visual).equals(Arrays.asList("Freelook")) && visual.W(freelook).getModule()==freelook,
                "Visual presents the existing Freelook object without exposing internal GUI modules");
        visual.setFilter("free look",false);
        check(visual.W(freelook).V$src$Z$1xhop3l(),"Freelook is discoverable by spaced name");
        visual.setFilter("",false);
        check(!combat.W(hidden).V$src$Z$1xhop3l() && combat.W(reach).V$src$Z$1xhop3l(),"hidden modules start hidden");

        ModuleComponent reachRow=combat.W(reach); reachRow.expandValueComponents();
        ClientSettings.inevitableStack.closed.clear();
        combat.setFilter("combat kill",false);
        check(combat.W(aura).V$src$Z$1xhop3l() && !reachRow.V$src$Z$1xhop3l(),"filter uses presentation group and name");
        check(!reachRow.isExpanded() && ClientSettings.inevitableStack.closed.contains(reachRow),"filtering hidden row closes its editors");
        combat.setFilter("",true);
        check(reachRow.V$src$Z$1xhop3l() && !combat.W(aura).V$src$Z$1xhop3l(),"favorites filter");
        ClientSettings.moduleSearchActive=true;
        combat.setFilter("",false);
        check(combat.W(hidden).V$src$Z$1xhop3l(),"visibility editing reveals hidden row");
        reachRow.expandValueComponents(); combat.refreshFilteredRows();
        check(!reachRow.isExpanded(),"visibility editing closes values");
        ClientSettings.moduleSearchActive=false;
        combat.A$src$I$wwnvku();
        check(!combat.W(hidden).V$src$Z$1xhop3l(),"normal visibility restored after editing");

        reachRow.expandValueComponents();
        int builds=reachRow.builds;
        combat.syncModules();
        check(combat.W(reach)==reachRow && reachRow.builds==builds+1,"unchanged rows refresh expanded values without replacement");
        ClientSettings.activeComponent=reachRow;
        ClientSettings.inevitableStack.closed.clear();
        Mod added=new Mod(Category.COMBAT,"Aim"); Vape.INSTANCE.manager.mods.add(added);
        combat.syncModules();
        check(names(combat).equals(Arrays.asList("Aim","Hidden","KillAura","Reach")),"changed module inventory rebuilds sorted rows");
        check(combat.W(reach)!=reachRow && combat.W(reach).isExpanded(),"visible expansion survives rebuild");
        check(ClientSettings.inevitableStack.closed.contains(reachRow) && ClientSettings.activeComponent==null,"old row and focus released");
        script.present=false; ext.syncModules(); check(names(ext).isEmpty(),"removed script no longer appears");
        script.present=true; ext.syncModules(); check(names(ext).equals(Arrays.asList("Speed")),"reloaded script reappears");

        combat.w(); check(combat.q(),"panel collapsed");
        for(GuiComponent c:combat.f())if(!(c instanceof FrameHeaderComponent))check(!c.V$src$Z$1xhop3l(),"collapsed rows hidden");
        combat.setFilter("reach",false);
        check(!combat.q() && combat.W(reach).V$src$Z$1xhop3l() && !combat.W(aura).V$src$Z$1xhop3l(),
                "a search temporarily opens collapsed panels and shows only matching rows");
        combat.A$src$I$wwnvku();
        check(combat.W(reach).V$src$Z$1xhop3l(),"header refresh preserves search results");
        combat.setFilter("  ",false);
        check(combat.q() && !combat.W(reach).V$src$Z$1xhop3l(),"clearing the query restores the original collapsed state");
        combat.setFilter("",true);
        check(!combat.q() && combat.W(reach).V$src$Z$1xhop3l(),"favorites filter also reveals collapsed results");
        combat.w(); combat.w();
        combat.setFilter("",false);
        check(!combat.q() && combat.W(reach).V$src$Z$1xhop3l(),"explicit header toggles during filtering set the restored state");
        combat.setFilter("hidden",false);
        check(!combat.W(hidden).V$src$Z$1xhop3l(),"search does not expose a user-hidden module");
        combat.setFilter("",false);
        JsonObject saved=new JsonObject(); saved.assigned=true; combat.t(saved);
        check(combat.hasLayout(),"stored coordinates mark panel positioned"); combat.clearLayout();
        check(!combat.hasLayout(),"layout reset clears saved position marker");
        System.out.println("Inevitable module grouping, filtering and refresh checks passed (headless component doubles)");
    }
}
