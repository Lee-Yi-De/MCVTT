package star;

import java.util.*;
import static star.Table.*;

/** Refresh a UI command's transport revision only when the same choice is still
 * displayed. The server independently verifies the current revision and rules. */
final class Intent {
    final String actor;
    final List<String> targets;
    final String frozen;
    View seen;
    boolean valid=true;
    Intent(View view,String actor,List<String> targets){
        this.actor=actor;this.targets=List.copyOf(targets);
        seen=view;frozen=describe(view);
    }
    String describe(View v){
        var a=v.get(actor);
        var state=new ArrayList<Object>();
        Collections.addAll(state,v.me,v.gm,v.scene,v.dim,v.order,v.turn,v.round,v.busy,v.review,
            v.autoSave,v.playing.get(v.me),v.can(a),a,v.prompts,v.party==null?"":v.party.lead(),
            v.party==null?"":v.party.director(),v.notice==null?"":v.notice.token(),
            v.notice==null?"":v.notice.responder());
        for(String key:targets){state.add(v.target(actor,key));state.add(v.get(key));}
        return G.toJson(state);
    }
    boolean current(View v){
        if(v==null||!valid)return false;
        if(seen!=v){seen=v;valid=frozen.equals(describe(v));}
        return valid;
    }
}
