package ru.vot;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/** Only read the scope of our package. Do not copy or edit LSPosed's config. */
public final class ScopeCheck {
    public static void main(String[] args) {
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase("/data/adb/lspd/config/modules_config.db",null,
                SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
            String sql="SELECT enabled, EXISTS (SELECT 1 FROM scope WHERE mid=m.mid AND app_pkg_name=? AND user_id=0) FROM modules m WHERE module_pkg_name=?";
            try(Cursor c=db.rawQuery(sql,new String[]{"com.google.android.youtube","ru.vot.youtube"})){
                if(!c.moveToFirst()){System.out.println("VOT is not registered");return;}
                System.out.println("VOT enabled="+c.getInt(0)+" YouTube user 0="+c.getInt(1));
            }
        }
    }
}
