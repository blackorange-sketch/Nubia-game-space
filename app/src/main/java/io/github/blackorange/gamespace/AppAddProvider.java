package io.github.blackorange.gamespace;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

// Answers the system where Nubia's Game Space would. Read by (Android 13, Nubia Z50S Pro global ROM):
//  - com.android.server.scene.GameDetector (ZteSceneDecisionService: the performance scene):
//      query(content://cn.nubia.gamelauncher.db.AppAddProvider/appadd?notify=false), column "component",
//      rows "package,Activity" - and call("getAllWhiteList") -> Bundle with an ArrayList<String> "whiteList";
//  - the game mode controllers, GameStrengthenModeCtrl, AutoFpsController, the SystemUI's GameSpaceController:
//      the same query.
public class AppAddProvider extends ContentProvider {
    static final String TAG = "GameSpace";

    @Override
    public boolean onCreate() {
        Log.i(TAG, "provider up");
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        GameWatcher.syncAsync(getContext());   // the system asks when a game starts: is the watcher running?
        List<String> comps = Games.components(getContext());
        // the columns Nubia's database has as far as is known; the system reads "component"
        MatrixCursor c = new MatrixCursor(new String[]{"_id", "component", "packagename", "position"});
        int id = 1;
        for (String comp : comps) {
            String pkg = comp.substring(0, comp.indexOf(','));
            c.addRow(new Object[]{id, comp, pkg, id - 1});
            id++;
        }
        Log.i(TAG, "list asked for (" + uri + ", by uid " + android.os.Binder.getCallingUid() + "): " + comps.size() + " game(s)");
        return c;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        GameWatcher.syncAsync(getContext());
        Bundle b = new Bundle();
        ArrayList<String> pkgs = new ArrayList<>();
        for (String comp : Games.components(getContext())) pkgs.add(comp.substring(0, comp.indexOf(',')));
        if ("getAllWhiteList".equals(method)) b.putStringArrayList("whiteList", pkgs);
        Log.i(TAG, "call " + method + " (by uid " + android.os.Binder.getCallingUid() + "): " + pkgs.size() + " game(s)");
        return b;
    }

    @Override public String getType(Uri uri) { return "vnd.android.cursor.dir/appadd"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
