package ru.teacher.helper;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    DB db;
    LinearLayout page, nav;
    String screen = "Главная";
    int ink = Color.rgb(35,48,70), blue = Color.rgb(54,105,190), pale = Color.rgb(242,246,252);

    public void onCreate(Bundle b) {
        super.onCreate(b);
        db = new DB(this);
        getWindow().setStatusBarColor(ink);
        showHome();
    }
    TextView text(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(4,8,4,8); return t;
    }
    Button button(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false);
        b.setOnClickListener(v -> r.run()); return b;
    }
    void base(String title) {
        screen = title;
        LinearLayout outer = new LinearLayout(this); outer.setOrientation(1); outer.setBackgroundColor(pale);
        outer.setPadding(16,12,16,8);
        TextView head = text("РУССКИЙ ЯЗЫК  ·  " + title, 19, ink); head.setTypeface(null,1);
        outer.addView(head);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this); page.setOrientation(1); page.setPadding(0,8,0,12);
        scroll.addView(page); outer.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        nav = new LinearLayout(this); nav.setOrientation(0);
        String[] tabs = {"Главная","Журнал","Посещаемость","Задания","Группы"};
        for(String tab:tabs) {
            Button x = new Button(this); x.setText(tab); x.setTextSize(10); x.setAllCaps(false);
            x.setPadding(0,4,0,4); x.setOnClickListener(v -> open(tab));
            nav.addView(x,new LinearLayout.LayoutParams(0,-2,1));
        }
        outer.addView(nav); setContentView(outer);
    }
    void open(String s) {
        if(s.equals("Главная")) showHome();
        else if(s.equals("Журнал")) showGrades();
        else if(s.equals("Посещаемость")) showAttendance();
        else if(s.equals("Задания")) showTasks();
        else showGroups();
    }
    void title(String s) { TextView t=text(s,17,ink); t.setTypeface(null,1); page.addView(t); }
    void action(String s, Runnable r) { Button b=button(s,r); page.addView(b); }
    void line(String s) { page.addView(text(s,14,ink)); }
    void showHome() {
        base("Главная"); title("Добро пожаловать!");
        line("Ваш простой рабочий журнал преподавателя.");
        line("Все данные хранятся на телефоне. Интернет не нужен.");
        int students=db.count("students"), groups=db.count("groups"), tasks=db.count("tasks");
        title("Сейчас в приложении");
        line("Групп: "+groups+"     Студентов: "+students+"     Заданий: "+tasks);
        action("＋ Добавить группу",()->addGroup());
        action("＋ Добавить студента",()->addStudent());
        action("Открыть журнал оценок",()->showGrades());
        action("Экспортировать журнал (CSV)",()->exportCsv());
        line("Подсказка: сначала создайте группу, затем добавьте студентов.");
    }
    void showGroups() {
        base("Группы"); title("Учебные группы");
        action("＋ Новая группа",()->addGroup());
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM groups ORDER BY name",null);
        while(c.moveToNext()) {
            int id=c.getInt(0); String name=c.getString(1);
            line("• "+name+"  ·  "+db.countFor("students","group_id",id)+" студентов");
            action("Открыть "+name,()->showGroup(id,name));
            action("Переименовать группу",()->renameGroup(id));
            action("Удалить группу",()->deleteGroup(id,name));
        } c.close();
    }
    void renameGroup(int id) {
        EditText e=new EditText(this);e.setText(db.groupName(id));
        new AlertDialog.Builder(this).setTitle("Название группы").setView(e)
          .setPositiveButton("Сохранить",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty())db.exec("UPDATE groups SET name=? WHERE id=?",n,""+id);showGroups();})
          .setNegativeButton("Отмена",null).show();
    }
    void deleteGroup(int id,String name) {
        new AlertDialog.Builder(this).setTitle("Удалить группу "+name+"?")
          .setMessage("Вместе с группой будут удалены её студенты, оценки и отметки посещаемости.")
          .setPositiveButton("Удалить",(d,w)->{Cursor c=db.getReadableDatabase().rawQuery("SELECT id FROM students WHERE group_id=?",new String[]{""+id});ArrayList<Integer> ids=new ArrayList<>();while(c.moveToNext())ids.add(c.getInt(0));c.close();for(int sid:ids){db.exec("DELETE FROM grades WHERE student_id=?",""+sid);db.exec("DELETE FROM attendance WHERE student_id=?",""+sid);}db.exec("DELETE FROM students WHERE group_id=?",""+id);db.exec("DELETE FROM tasks WHERE group_id=?",""+id);db.exec("DELETE FROM groups WHERE id=?",""+id);showGroups();})
          .setNegativeButton("Отмена",null).show();
    }
    void showGroup(int id,String name) {
        base("Группа "+name); title("Студенты");
        action("＋ Добавить студента",()->addStudentTo(id));
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM students WHERE group_id=? ORDER BY name",new String[]{""+id});
        while(c.moveToNext()) {
            int sid=c.getInt(0); String n=c.getString(1);
            line("• "+n+"   Средний балл: "+db.average(sid));
            action("＋ Оценка для "+n,()->addGrade(sid,n));
            action("Изменить ФИО",()->editStudent(sid,id,name,n));
            action("Удалить студента",()->deleteStudent(sid,id,name));
        } c.close();
        action("← К группам",()->showGroups());
    }
    void showGrades() {
        base("Журнал"); title("Оценки студентов");
        action("＋ Поставить оценку",()->chooseStudentForGrade());
        Cursor c=db.getReadableDatabase().rawQuery(
          "SELECT s.name,g.name,gr.mark,gr.topic,gr.created FROM grades gr JOIN students s ON s.id=gr.student_id JOIN groups g ON g.id=s.group_id ORDER BY gr.id DESC LIMIT 100",null);
        while(c.moveToNext()) line(c.getString(0)+" ("+c.getString(1)+")  ·  "+c.getInt(2)+"  ·  "+c.getString(3)+"  ·  "+c.getString(4));
        c.close();
        line("Средний балл рассчитывается автоматически по всем оценкам студента.");
    }
    void showAttendance() {
        base("Посещаемость"); title("Учёт посещаемости");
        action("＋ Отметить посещаемость",()->chooseAttendance());
        Cursor c=db.getReadableDatabase().rawQuery("SELECT s.name,g.name,a.status,a.day FROM attendance a JOIN students s ON s.id=a.student_id JOIN groups g ON g.id=s.group_id ORDER BY a.id DESC LIMIT 100",null);
        while(c.moveToNext()) line(c.getString(0)+" ("+c.getString(1)+") · "+c.getString(2)+" · "+c.getString(3));
        c.close();
    }
    void showTasks() {
        base("Задания"); title("Домашние задания");
        action("＋ Добавить задание",()->addTask());
        Cursor c=db.getReadableDatabase().rawQuery("SELECT t.id,t.title,t.details,g.name,t.deadline FROM tasks t LEFT JOIN groups g ON g.id=t.group_id ORDER BY t.id DESC",null);
        while(c.moveToNext()) { int tid=c.getInt(0); line("• "+c.getString(1)+" — "+c.getString(3)+"\n"+c.getString(2)+"\nСрок: "+c.getString(4)); action("Удалить это задание",()->new AlertDialog.Builder(this).setMessage("Удалить задание?").setPositiveButton("Удалить",(d,w)->{db.exec("DELETE FROM tasks WHERE id=?",""+tid);showTasks();}).setNegativeButton("Отмена",null).show()); }
        c.close();
    }
    void addGroup() {
        EditText e=new EditText(this); e.setHint("Например: Р-21");
        new AlertDialog.Builder(this).setTitle("Новая группа").setView(e)
          .setPositiveButton("Сохранить",(d,w)->{String n=e.getText().toString().trim(); if(!n.isEmpty()) db.exec("INSERT INTO groups(name) VALUES(?)",n); showGroups();})
          .setNegativeButton("Отмена",null).show();
    }
    void addStudent(){ chooseGroup(true); }
    void addStudentTo(int gid){ EditText e=new EditText(this); e.setHint("Фамилия и имя"); new AlertDialog.Builder(this).setTitle("Новый студент").setView(e)
      .setPositiveButton("Добавить",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty())db.exec("INSERT INTO students(name,group_id) VALUES(?,?)",n,""+gid);showGroup(gid,db.groupName(gid));})
      .setNegativeButton("Отмена",null).show(); }
    void editStudent(int sid,int gid,String groupName,String oldName) {
        EditText e=new EditText(this); e.setText(oldName); e.setHint("Фамилия и имя");
        new AlertDialog.Builder(this).setTitle("Изменить студента").setView(e)
          .setPositiveButton("Сохранить",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty())db.exec("UPDATE students SET name=? WHERE id=?",n,""+sid);showGroup(gid,groupName);})
          .setNegativeButton("Отмена",null).show();
    }
    void deleteStudent(int sid,int gid,String groupName) {
        new AlertDialog.Builder(this).setTitle("Удалить студента?")
          .setMessage("Будут удалены оценки и посещаемость этого студента.")
          .setPositiveButton("Удалить",(d,w)->{db.exec("DELETE FROM grades WHERE student_id=?",""+sid);db.exec("DELETE FROM attendance WHERE student_id=?",""+sid);db.exec("DELETE FROM students WHERE id=?",""+sid);showGroup(gid,groupName);})
          .setNegativeButton("Отмена",null).show();
    }
    void chooseGroup(boolean student) {
        ArrayList<Integer> ids=new ArrayList<>(); ArrayList<String> names=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM groups ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));}c.close();
        if(names.isEmpty()){new AlertDialog.Builder(this).setMessage("Сначала создайте группу.").setPositiveButton("Создать",(d,w)->addGroup()).setNegativeButton("Закрыть",null).show();return;}
        new AlertDialog.Builder(this).setTitle("Выберите группу").setItems(names.toArray(new String[0]),(d,w)->addStudentTo(ids.get(w))).show();
    }
    void chooseStudentForGrade() {
        ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM students ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));}c.close();
        if(names.isEmpty()){new AlertDialog.Builder(this).setMessage("Сначала добавьте студентов.").setPositiveButton("OK",null).show();return;}
        new AlertDialog.Builder(this).setTitle("Выберите студента").setItems(names.toArray(new String[0]),(d,w)->addGrade(ids.get(w),names.get(w))).show();
    }
    void addGrade(int sid,String name) {
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);
        EditText mark=new EditText(this);mark.setHint("Оценка: 2, 3, 4 или 5");mark.setInputType(2);
        EditText topic=new EditText(this);topic.setHint("Тема / вид работы");
        box.addView(mark);box.addView(topic);
        new AlertDialog.Builder(this).setTitle("Оценка: "+name).setView(box)
          .setPositiveButton("Сохранить",(d,w)->{try{int m=Integer.parseInt(mark.getText().toString());if(m>=2&&m<=5)db.exec("INSERT INTO grades(student_id,mark,topic,created) VALUES(?,?,?,?)",""+sid,""+m,topic.getText().toString(),new java.text.SimpleDateFormat("dd.MM.yyyy",java.util.Locale.getDefault()).format(new Date()));}catch(Exception ignored){}showGrades();})
          .setNegativeButton("Отмена",null).show();
    }
    void chooseAttendance() {
        ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM students ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));}c.close();
        if(names.isEmpty()){line("Сначала добавьте студентов.");return;}
        new AlertDialog.Builder(this).setTitle("Выберите студента").setItems(names.toArray(new String[0]),(d,w)->{
            String[] statuses={"Присутствует","Отсутствует","Опоздал"};
            new AlertDialog.Builder(this).setTitle(names.get(w)).setItems(statuses,(dd,ww)->{
                String day=new java.text.SimpleDateFormat("dd.MM.yyyy",java.util.Locale.getDefault()).format(new Date());
                db.exec("INSERT INTO attendance(student_id,status,day) VALUES(?,?,?)",""+ids.get(w),statuses[ww],day);showAttendance();
            }).show();
        }).show();
    }
    void addTask() {
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);
        EditText t=new EditText(this);t.setHint("Название задания");
        EditText d=new EditText(this);d.setHint("Описание");
        EditText date=new EditText(this);date.setHint("Срок сдачи");
        box.addView(t);box.addView(d);box.addView(date);
        ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT id,name FROM groups ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));}c.close();
        if(names.isEmpty()){new AlertDialog.Builder(this).setMessage("Сначала создайте группу.").setPositiveButton("OK",null).show();return;}
        final int[] selected={0};
        new AlertDialog.Builder(this).setTitle("Новое задание").setView(box)
          .setSingleChoiceItems(names.toArray(new String[0]),0,(di,which)->selected[0]=which)
          .setPositiveButton("Сохранить",(di,w)->{if(t.length()>0)db.exec("INSERT INTO tasks(title,details,deadline,group_id) VALUES(?,?,?,?)",t.getText().toString(),d.getText().toString(),date.getText().toString(),""+ids.get(selected[0]));showTasks();})
          .setNegativeButton("Отмена",null).show();
    }
    void exportCsv() {
        StringBuilder out=new StringBuilder("Студент;Группа;Оценка;Тема\\n");
        Cursor c=db.getReadableDatabase().rawQuery("SELECT s.name,g.name,gr.mark,gr.topic FROM grades gr JOIN students s ON s.id=gr.student_id JOIN groups g ON g.id=s.group_id",null);
        while(c.moveToNext())out.append(c.getString(0)).append(';').append(c.getString(1)).append(';').append(c.getInt(2)).append(';').append(c.getString(3)).append("\\n");c.close();
        Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/csv");send.putExtra(Intent.EXTRA_SUBJECT,"Журнал оценок");
        send.putExtra(Intent.EXTRA_TEXT,out.toString());
        try{startActivity(Intent.createChooser(send,"Отправить журнал"));}catch(Exception e){line("Не удалось открыть отправку.");}
    }
    class DB extends SQLiteOpenHelper {
        DB(Context c){super(c,"teacher.db",null,1);}
        public void onCreate(SQLiteDatabase d){
            d.execSQL("CREATE TABLE groups(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT UNIQUE)");
            d.execSQL("CREATE TABLE students(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,group_id INTEGER)");
            d.execSQL("CREATE TABLE grades(id INTEGER PRIMARY KEY AUTOINCREMENT,student_id INTEGER,mark INTEGER,topic TEXT,created TEXT)");
            d.execSQL("CREATE TABLE attendance(id INTEGER PRIMARY KEY AUTOINCREMENT,student_id INTEGER,status TEXT,day TEXT)");
            d.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT,details TEXT,deadline TEXT,group_id INTEGER)");
        }
        public void onUpgrade(SQLiteDatabase d,int a,int b){}
        void exec(String sql,String...args){getWritableDatabase().execSQL(sql,args);}
        int count(String table){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+table,null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        int countFor(String table,String col,int id){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+table+" WHERE "+col+"=?",new String[]{""+id});c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        String average(int sid){Cursor c=getReadableDatabase().rawQuery("SELECT AVG(mark) FROM grades WHERE student_id=?",new String[]{""+sid});c.moveToFirst();double a=c.isNull(0)?0:c.getDouble(0);c.close();return a==0?"—":String.format(java.util.Locale.getDefault(),"%.2f",a);}
        String groupName(int id){Cursor c=getReadableDatabase().rawQuery("SELECT name FROM groups WHERE id=?",new String[]{""+id});String n="";if(c.moveToFirst())n=c.getString(0);c.close();return n;}
    }
}