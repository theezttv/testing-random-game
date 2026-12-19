import zero.GameApp;
import zero.Sound;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;

import static java.lang.Math.*;

/** ASHFALL - a native Zero GameApp. All game classes live in this file. */
public class Main extends GameApp {
    static final int W = 1280, H = 720, TILE = 32, COLS = 72, ROWS = 45;
    static final int WORLD_W = COLS * TILE, WORLD_H = ROWS * TILE, RADIUS = 15;
    static final int HOME = 0, LIVE = 1, PAUSED = 2, LOST = 3, WON = 4;
    static final String[] MAP = {"Dust Crossing", "Freight Yard", "Reactor Nine"};
    static final String[] MODE = {"EASY", "NORMAL", "HARD"};
    static final String[] WEAPON = {"RIFLE", "SMG", "SHOTGUN"};
    static final String[] ROLE = {"Balanced", "Rapid fire", "Close range"};
    static final int[] MAG = {30, 42, 7}, POWER = {32, 19, 22};
    static final double[] INTERVAL = {.135, .074, .59}, LOAD = {1.45, 1.25, 1.8};
    static final String[] AUDIO = {"rifle","smg","pump","raider","reload","hit",
                                  "select","hurt","lost","clear","aid"};

    // Level data is in 32-pixel cells. Each row is x, y, width, height, material.
    // 0 = cargo box, 1 = concrete, 2 = container, 3 = wreck, 4 = turbine housing.
    static final int[][][] MAPS = {
        {
            {7,6,7,3,2},{19,4,2,8,1},{30,7,5,2,3},{47,5,4,4,0},{58,8,8,2,1},
            {6,17,3,3,0},{14,22,5,2,3},{24,15,7,2,1},{27,24,3,3,0},
            {40,14,3,6,2},{45,24,5,2,3},{54,15,3,3,0},{60,20,2,7,1},
            {4,32,8,2,1},{17,31,3,7,2},{26,36,4,4,0},{34,29,6,2,1},
            {43,34,2,5,3},{51,29,3,3,0},{57,36,8,3,2},{65,31,3,3,0}
        },{
            {5,4,3,8,2},{13,6,8,3,2},{26,5,3,3,0},{33,4,3,8,2},{44,7,8,3,2},
            {55,4,3,3,0},{62,5,3,8,2},{5,18,8,3,2},{16,15,3,3,0},
            {21,13,3,8,2},{28,16,7,3,2},{42,15,3,8,2},{51,14,3,7,1},{58,18,8,3,2},
            {9,26,3,8,2},{17,25,7,2,1},{28,22,3,3,0},{32,27,8,3,2},{47,26,3,3,0},
            {55,25,3,8,2},{62,28,5,2,3},{4,38,8,3,2},{19,32,3,8,2},
            {25,35,8,3,2},{38,35,3,3,0},{44,33,3,8,2},{52,37,8,3,2},{64,35,3,4,0}
        },{
            {4,4,5,5,4},{13,7,8,2,1},{25,4,4,4,0},{33,4,6,6,4},{44,5,2,7,1},
            {51,6,7,3,2},{62,5,5,5,4},{8,13,2,7,1},{15,14,5,5,4},{25,13,6,2,1},
            {34,15,4,4,4},{43,16,7,2,1},{54,14,4,4,0},{62,16,2,8,1},
            {4,25,7,3,2},{16,23,2,7,1},{22,21,5,5,4},{30,23,2,6,1},{41,21,2,6,1},
            {47,22,5,5,4},{56,24,3,3,0},{61,29,7,2,1},{7,34,5,5,4},{16,35,7,3,2},
            {24,30,3,3,0},{28,36,7,2,1},{35,29,5,5,4},{43,36,3,3,0},
            {48,31,8,2,1},{56,36,5,5,4},{65,35,2,6,1}
        }
    };
    static final int[][][] SPAWNS = {
        {{22,21},{50,17},{41,31},{10,10},{62,34}},
        {{24,23},{46,18},{39,11},{14,29},{54,32},{32,39},{58,11},{8,7},{62,39}},
        {{24,18},{47,19},{38,11},{45,30},{19,27},{55,28},{13,10},
         {57,11},{6,22},{65,25},{15,39},{39,39},{51,37},{30,10}}
    };

    static class Fighter {
        double x, y, angle, cool, flash, hurt, stride, alert, exposed, turn;
        int hp, maxHp, side = 1;
        boolean kit;
        Fighter(double x, double y, int health) {
            this.x = x;
            this.y = y;
            hp = maxHp = health;
        }
    }
    static class Shot {
        double x, y, dx, dy, speed, remaining, traveled;
        int damage;
        boolean friendly;
    }
    static class Spark {
        double x, y, vx, vy, time, life;
        Color color;
    }
    static class Wall {
        int x, y, w, h, kind;
        Wall(int[] row) {
            x = row[0]*TILE; y = row[1]*TILE;
            w = row[2]*TILE; h = row[3]*TILE; kind = row[4];
        }
        boolean overlaps(double px, double py, double margin) {
            return px > x-margin && px < x+w+margin && py > y-margin && py < y+h+margin;
        }
        // Slab intersection. Distance along a unit ray, also when the ray grazes a corner.
        double entry(double px, double py, double dx, double dy, double pad) {
            double enter = 0, leave = Double.POSITIVE_INFINITY;
            if (abs(dx) < 1e-10) {
                if (px < x-pad || px > x+w+pad) return Double.POSITIVE_INFINITY;
            } else {
                double a = (x-pad-px)/dx, b = (x+w+pad-px)/dx;
                enter = max(enter, min(a,b)); leave = min(leave, max(a,b));
            }
            if (abs(dy) < 1e-10) {
                if (py < y-pad || py > y+h+pad) return Double.POSITIVE_INFINITY;
            } else {
                double a = (y-pad-py)/dy, b = (y+h+pad-py)/dy;
                enter = max(enter, min(a,b)); leave = min(leave, max(a,b));
            }
            return leave >= enter ? enter : Double.POSITIVE_INFINITY;
        }
    }

    final ArrayList<Wall> walls = new ArrayList<>();
    final ArrayList<Fighter> enemies = new ArrayList<>();
    final ArrayList<Shot> shots = new ArrayList<>();
    final ArrayList<Spark> sparks = new ArrayList<>();
    final int[] route = new int[COLS*ROWS], queue = new int[COLS*ROWS];
    final boolean[] blocked = new boolean[COLS*ROWS];
    static final int[] STEPS = {-1,1,-COLS,COLS};
    final Random rng = new Random();
    final double[] best = new double[3];
    final Sound[] sounds = new Sound[AUDIO.length];
    Fighter player;
    int screen = HOME, level, gun, ammo, kills, targetCell = -1, cachedMap = -1;
    int healed;
    double camX, camY, timer, clock, reload, hitMark, shake, lastHit, notifyTime;
    boolean muted, waitRelease;
    Image poster, ground;
    GraphicsContext g;

    public static void main(String[] args) { launch(args); }

    @Override public void settings() {
        size(W, H);
        title("ASHFALL   //   Sector 09");
    }
    @Override public void setup() {
        g = graphics();
        try { poster = loadImage("/assets/ashfall.png"); }
        catch (RuntimeException e) { System.err.println("Menu art unavailable: " + e.getMessage()); }
        for (int i=0; i<sounds.length; i++) {
            try { sounds[i] = loadSound("/assets/" + AUDIO[i] + ".wav"); }
            catch (RuntimeException e) { System.err.println("Audio unavailable: " + e.getMessage()); }
        }
    }
    void sfx(int i) {
        if (muted || sounds[i] == null) return;
        try { sounds[i].play(); }
        catch (RuntimeException e) { sounds[i] = null; }
    }
    void setScreen(int next) {
        screen = next;
        waitRelease = mouseDown();
        canvas().setCursor(next == LIVE ? Cursor.NONE : Cursor.DEFAULT);
    }
    void deploy() {
        enemies.clear(); shots.clear(); sparks.clear(); walls.clear();
        for (int[] spec : MAPS[level]) walls.add(new Wall(spec));
        player = new Fighter(36*TILE, 22*TILE, 100);
        int index = 0;
        for (int[] spawn : SPAWNS[level]) {
            Fighter f = new Fighter(spawn[0]*TILE+16, spawn[1]*TILE+16, 70+level*12);
            f.side = index%2 == 0 ? 1 : -1;
            f.alert = .75 + index*(1.75-.36*level);
            f.angle = atan2(player.y-f.y,player.x-f.x);
            enemies.add(f);
            index++;
        }
        for (int i=0; i<blocked.length; i++)
            blocked[i] = !free(cx(i),cy(i));
        targetCell = -1;
        findRoutes();
        if (cachedMap != level) {
            ground = makeGround();
            cachedMap = level;
        }
        ammo = MAG[gun]; kills = 0;
        timer = reload = hitMark = shake = notifyTime = 0;
        follow();
        setScreen(LIVE);
        sfx(6);
    }
    boolean over(double x, double y, double w, double h) {
        return mouseX() >= x && mouseX() < x+w && mouseY() >= y && mouseY() < y+h;
    }
    @Override public void update(double seconds) {
        clock += seconds;
        boolean click = mousePressed();
        boolean esc = keyPressed(KeyCode.ESCAPE);
        boolean enter = keyPressed(KeyCode.ENTER);
        if (keyPressed(KeyCode.M) || (screen==HOME && click && over(1100,30,132,38))) {
            muted = !muted;
            sfx(6);
        }
        if (screen == HOME) {
            for (int i=0; i<3; i++) {
                if (click && over(60+174*i,228,164,108)) { gun=i; sfx(6); }
                if (click && over(60+174*i,391,164,86)) { level=i; sfx(6); }
            }
            if (enter || (click && over(60,520,512,62))) deploy();
            return;
        }
        if (screen != LIVE) {
            boolean primary = enter || (click && over(462,376,356,50));
            boolean second = click && over(462,438,356,46);
            boolean next = screen==WON && level<2;
            boolean threeButtons = screen==PAUSED || next;
            boolean home = threeButtons ? click && over(462,496,356,46) : second;
            if (screen==PAUSED && (esc || primary)) { setScreen(LIVE); sfx(6); }
            else if (home || esc) { setScreen(HOME); sfx(6); }
            else if (primary || second) {
                if (primary && next) level++;
                deploy();
            }
            return;
        }
        if (esc || !windowFocused()) { setScreen(PAUSED); sfx(6); return; }
        if (!mouseDown()) waitRelease = false;
        if (keyPressed(KeyCode.R)) beginReload();
        double dx = (keyDown(KeyCode.D)?1:0) - (keyDown(KeyCode.A)?1:0);
        double dy = (keyDown(KeyCode.S)?1:0) - (keyDown(KeyCode.W)?1:0);
        int steps = max(1,(int)ceil(seconds*120));
        for (int i=0; i<steps && screen==LIVE; i++)
            tick(seconds/steps,dx,dy,!waitRelease && (mouseDown() || (click && i==0)));
    }
    void follow() {
        camX = clamp(player.x-W/2,0,WORLD_W-W);
        camY = clamp(player.y-H/2,0,WORLD_H-H);
    }
    static double clamp(double v, double lo, double hi) { return max(lo,min(hi,v)); }
    void beginReload() {
        if (ammo < MAG[gun] && reload <= 0) { reload = LOAD[gun]; sfx(4); }
    }
    void tick(double dt, double dx, double dy, boolean fire) {
        timer += dt;
        hitMark = max(0,hitMark-dt); shake = max(0,shake-30*dt);
        notifyTime = max(0,notifyTime-dt);
        updateBody(player,dt);
        move(player,dx,dy,245*dt);
        follow();
        player.angle = atan2(mouseY()+camY-player.y,mouseX()+camX-player.x);
        if (reload > 0) {
            reload = max(0,reload-dt);
            if (reload==0) ammo = MAG[gun];
        }
        if (fire && player.cool<=0 && reload==0 && ammo>0) {
            shoot(player);
            if (--ammo==0) beginReload();
        }
        findRoutes();
        for (Fighter f : enemies) {
            if (f.hp>0) think(f,dt);
            else if (f.kit && player.hp<100 && hypot(f.x-player.x,f.y-player.y)<35) {
                f.kit=false; healed=min(25,100-player.hp); player.hp+=healed; notifyTime=1.25; sfx(10);
            }
        }
        for (int i=shots.size()-1;i>=0;i--) {
            Shot b = shots.get(i);
            if (!advance(b,dt*b.speed)) shots.remove(i);
        }
        for (int i=sparks.size()-1;i>=0;i--) {
            Spark p=sparks.get(i);
            p.x+=p.vx*dt; p.y+=p.vy*dt; p.time-=dt;
            if (p.time<=0) sparks.remove(i);
        }
        if (player.hp<=0) { setScreen(LOST); sfx(8); }
        else if (kills==enemies.size()) {
            if (best[level]==0 || timer<best[level]) best[level]=timer;
            setScreen(WON); sfx(9);
        }
    }

    // Navigation. A single breadth-first field leads all raiders around solid cover.
    static double cx(int i) { return (i%COLS)*TILE+16; }
    static double cy(int i) { return (i/COLS)*TILE+16; }
    static int cell(Fighter f) { return (int)(f.y/TILE)*COLS+(int)(f.x/TILE); }
    boolean free(double x, double y) {
        if (x<32+RADIUS || y<32+RADIUS || x>WORLD_W-32-RADIUS || y>WORLD_H-32-RADIUS)
            return false;
        for (Wall w:walls) if (w.overlaps(x,y,RADIUS)) return false;
        return true;
    }
    void findRoutes() {
        int goal=cell(player);
        if (goal==targetCell) return;
        targetCell=goal;
        Arrays.fill(route,-1);
        queue[0]=goal;
        route[goal]=goal;
        int tail=1;
        for (int head=0;head<tail;head++) {
            int p=queue[head];
            for (int step:STEPS) {
                int q=p+step;
                if (!blocked[q] && route[q]<0) {
                    route[q]=p;
                    queue[tail++]=q;
                }
            }
        }
    }
    void updateBody(Fighter f,double dt) {
        f.cool-=dt;
        f.flash=max(0,f.flash-dt);
        f.hurt=max(0,f.hurt-dt);
    }
    void move(Fighter f,double dx,double dy,double amount) {
        double d=hypot(dx,dy);
        if (d<.00001) return;
        double x=f.x+dx*amount/d, y=f.y+dy*amount/d;
        if (free(x,f.y)) f.x=x;
        if (free(f.x,y)) f.y=y;
        f.stride+=amount*.13;
    }
    double coverDistance(double x,double y,double dx,double dy,double pad) {
        double n=Double.POSITIVE_INFINITY;
        for (Wall w:walls) n=min(n,w.entry(x,y,dx,dy,pad));
        return n;
    }
    void think(Fighter f,double dt) {
        updateBody(f,dt);
        double dx=player.x-f.x, dy=player.y-f.y, d=max(.001,hypot(dx,dy));
        double ux=dx/d, uy=dy/d;
        f.angle=atan2(dy,dx);
        if (timer<f.alert && f.hp==f.maxHp && (d>360 || timer<.7)) return;
        f.alert=0;
        boolean clear=coverDistance(f.x,f.y,ux,uy,2)>d;
        boolean visible=f.x>camX+18 && f.x<camX+W-18 && f.y>camY+18 && f.y<camY+H-18;
        boolean inRange=clear && visible && d<450+level*25;
        if (inRange) {
            f.exposed+=dt;
            if (f.exposed>.68-level*.12 && f.cool<=0) shoot(f);
        } else f.exposed=0;

        double speed=87+level*15, mx=ux, my=uy;
        if (inRange && d<300) {
            f.turn-=dt;
            if (f.turn<=0) { f.turn=1+rng.nextDouble()*1.3; f.side=-f.side; }
            double push=d<135 ? -1.5 : d>245 ? .8 : 0;
            mx=push*ux-uy*f.side; my=push*uy+ux*f.side;
            speed*=.66;
        } else if (coverDistance(f.x,f.y,ux,uy,RADIUS-.01)<d) {
            int here=cell(f), waypoint=here;
            // Look several cells ahead, but only through a corridor wide enough for a body.
            for (int i=0;i<7;i++) {
                int next=route[waypoint];
                if (next<0 || next==waypoint) break;
                double tx=cx(next)-f.x, ty=cy(next)-f.y, length=hypot(tx,ty);
                if (length>.01 && coverDistance(f.x,f.y,tx/length,ty/length,RADIUS-.01)<=length) break;
                waypoint=next;
            }
            mx=cx(waypoint)-f.x; my=cy(waypoint)-f.y;
        }
        move(f,mx,my,speed*dt);
        for (Fighter other:enemies) if (other!=f && other.hp>0) {
            double gap=hypot(f.x-other.x,f.y-other.y);
            if (gap<38) move(f,f.x-other.x,f.y-other.y,(38-gap)*dt*5);
        }
        if (d<36) move(f,-ux,-uy,(36-d)*dt*16);
    }

    // Combat. Sweep from the shooter's centre, including the length of the barrel.
    void shoot(Fighter f) {
        boolean mine=f==player;
        f.flash=.055;
        f.cool=mine ? INTERVAL[gun] : 1.37-.205*level+rng.nextDouble()*.4;
        int count=mine && gun==2 ? 8 : 1;
        if (mine) shake=gun==2 ? 5 : 1.8;
        sfx(mine ? gun : 3);
        for (int i=0;i<count;i++) {
            Shot b=new Shot();
            double spread=mine ? (gun==0 ? .012 : gun==1 ? .046 : .135) : .16-level*.032;
            double drift=count>1 ? (i+rng.nextDouble())/count : rng.nextDouble();
            double angle=f.angle+(2*drift-1)*spread;
            b.x=f.x; b.y=f.y; b.dx=cos(angle); b.dy=sin(angle);
            b.friendly=mine;
            b.speed=mine ? 1170 : 325+level*48;
            b.remaining=mine && gun==2 ? 500 : 1300;
            b.damage=mine ? POWER[gun] : 9+level*3;
            if (advance(b,40)) shots.add(b);
        }
    }
    static double bodyDistance(Shot b,Fighter f) {
        double dx=f.x-b.x, dy=f.y-b.y, along=dx*b.dx+dy*b.dy;
        double cross=dx*b.dy-dy*b.dx, disc=17*17-cross*cross;
        if (disc<0 || along+sqrt(disc)<0) return Double.POSITIVE_INFINITY;
        return max(0,along-sqrt(disc));
    }
    boolean advance(Shot b,double amount) {
        double step=min(b.remaining,amount);
        double closest=coverDistance(b.x,b.y,b.dx,b.dy,1.5);
        Fighter victim=null;
        if (b.friendly) {
            for (Fighter f:enemies) if (f.hp>0) {
                double t=bodyDistance(b,f);
                if (t<closest) { closest=t; victim=f; }
            }
        } else {
            double t=bodyDistance(b,player);
            if (t<closest) { closest=t; victim=player; }
        }
        double travel=min(step,closest);
        b.x+=b.dx*travel; b.y+=b.dy*travel;
        b.traveled+=travel; b.remaining-=travel;
        if (closest<=step) {
            if (victim!=null) {
                victim.hp=max(0,victim.hp-b.damage);
                victim.hurt=.32;
                if (victim==player) {
                    lastHit=atan2(-b.dy,-b.dx);
                    sfx(7); shake=5;
                } else {
                    if (hitMark<.09) sfx(5);
                    hitMark=.16;
                    if (victim.hp==0) {
                        kills++;
                        victim.kit=kills%3==0;
                        burst(victim.x,victim.y,18,RED);
                    }
                }
            }
            burst(b.x,b.y,6,victim==null ? GOLD : WHITE);
            return false;
        }
        return b.remaining>0 && b.x>32 && b.x<WORLD_W-32 && b.y>32 && b.y<WORLD_H-32;
    }
    void burst(double x,double y,int n,Color color) {
        for (int i=0;i<n;i++) {
            Spark p=new Spark();
            double a=rng.nextDouble()*PI*2,v=40+rng.nextDouble()*145;
            p.x=x; p.y=y; p.vx=cos(a)*v; p.vy=sin(a)*v;
            p.time=p.life=.08+rng.nextDouble()*.24;
            p.color=color;
            sparks.add(p);
        }
    }

    // Rendering helpers. The static scenery is baked once per map change.
    static final Color WHITE=c("f5f2df"), GOLD=c("ffb336"), RED=c("ff6248"),
        TEAL=c("70edcb"), INK=c("0c1315"), GREY=c("bfcbc6"), PANEL=c("0c1417eb"),
        EDGE=c("96a39c70"), SHADOW=c("090d1090");
    static Color c(String hex) { return Color.web("#"+hex); }
    final HashMap<Integer,Font> fonts=new HashMap<>();
    void box(double x,double y,double w,double h,Color color) {
        g.setFill(color); g.fillRect(x,y,w,h);
    }
    void frame(double x,double y,double w,double h,Color color,double thickness) {
        g.setStroke(color); g.setLineWidth(thickness); g.strokeRect(x,y,w,h);
    }
    void rule(double x,double y,double a,double b,Color color,double thickness) {
        g.setStroke(color); g.setLineWidth(thickness); g.strokeLine(x,y,a,b);
    }
    void disk(double x,double y,double r,Color color) {
        g.setFill(color); g.fillOval(x-r,y-r,2*r,2*r);
    }
    void ring(double x,double y,double r,Color color,double t) {
        g.setStroke(color); g.setLineWidth(t); g.strokeOval(x-r,y-r,r*2,r*2);
    }
    void label(String s,double x,double y,int size,Color color) {
        Font font=fonts.get(size);
        if (font==null) {
            font=Font.font("System",FontWeight.BOLD,size);
            fonts.put(size,font);
        }
        g.setFont(font); g.setFill(color); g.fillText(s,x,y);
    }
    void center(String s,double x,double y,int size,Color color) {
        g.setTextAlign(TextAlignment.CENTER);
        label(s,x,y,size,color);
        g.setTextAlign(TextAlignment.LEFT);
    }
    void titleText(String s,double x,double y,int size,double scale,Color color) {
        g.save(); g.translate(x,y); g.scale(scale,1);
        label(s,0,0,size,color); g.restore();
    }
    void stripe(double x,double y,double length,Color color) {
        for (int i=4;i<length-4;i+=12) rule(x+i,y+9,x+i+6,y,color,5);
    }
    Image makeGround() {
        Canvas map=new Canvas(WORLD_W,WORLD_H);
        GraphicsContext original=g;
        g=map.getGraphicsContext2D();
        Random r=new Random(128+level);
        Color base=c(new String[]{"786853","485859","46494d"}[level]);
        WritableImage tile=new WritableImage(288,288);
        for (int y=0;y<288;y++) for (int x=0;x<288;x++) {
            double v=.83+r.nextDouble()*.32+.035*sin(x*.14+y*.07)*cos(y*.12);
            tile.getPixelWriter().setColor(x,y,base.deriveColor(0,1,v,1));
        }
        for (int x=0;x<WORLD_W;x+=288) for (int y=0;y<WORLD_H;y+=288)
            g.drawImage(tile,x,y);
        Color seam=c("14171744"), dust=c("ebdbaf15"), paint=c("edd89c6d");
        int spacing=level==2 ? 96 : 144;
        for (int x=0;x<WORLD_W;x+=spacing) for (int y=0;y<WORLD_H;y+=spacing) {
            frame(x,y,spacing,spacing,seam,1);
            box(x+2,y+2,spacing-4,spacing-4,r.nextBoolean()?c("ffffff07"):c("00000009"));
            if (level==2) {
                box(x+6,y+6,4,4,seam); box(x+spacing-10,y+6,4,4,seam);
            }
        }
        if (level==0) {
            box(0,568,WORLD_W,278,c("252d32aa"));
            box(1024,0,254,WORLD_H,c("2a303395"));
            for (int i=0;i<WORLD_W;i+=100) {
                box(i,700,56,4,paint); box(i,712,56,4,paint);
                if (i<960 || i>1220) { box(i,585,98,4,paint); box(i,827,98,4,paint); }
            }
            for (int i=0;i<WORLD_H;i+=92) if (i<540 || i>836) box(1148,i,6,54,paint);
            for (int i=0;i<8;i++) { box(974,590+i*31,26,17,paint); box(1304,590+i*31,26,17,paint); }
        } else if (level==1) {
            for (int y:new int[]{361,639,1010}) {
                box(0,y-9,WORLD_W,97,seam);
                for (int x=0;x<WORLD_W;x+=32) box(x,y,11,78,c("2a252497"));
                for (int yy:new int[]{y+12,y+60}) {
                    box(0,yy,WORLD_W,8,c("202124")); box(0,yy,WORLD_W,3,c("85817a"));
                }
            }
        } else {
            for (int x=180;x<WORLD_W;x+=480) {
                box(x,0,86,WORLD_H,seam);
                for (int y=0;y<WORLD_H;y+=9) box(x+5,y,76,4,seam);
                for (int offset:new int[]{0,82}) box(x+offset,0,3,WORLD_H,paint);
            }
        }
        // Broken lane stencils, scorch marks, scattered stones and grass.
        for (int i=0;i<18;i++) {
            int x=65+(i%6)*370, y=110+(i/6)*520;
            titleText("0"+(level+1)+"  //  "+(char)('A'+i),x,y,46,.78,c("f8ebca36"));
            stripe(x,y+12,102,paint);
        }
        for (int i=0;i<300;i++) {
            double x=r.nextInt(WORLD_W),y=r.nextInt(WORLD_H),angle=r.nextDouble()*PI*2;
            for (int j=0;j<10;j++) {
                double a=x+cos(angle)*r.nextInt(26),b=y+sin(angle)*r.nextInt(26);
                rule(x,y,a,b,seam,r.nextDouble()*2+.3);
                if (j==4) rule(x,y,x-18,y+4,seam,1);
                x=a; y=b; angle+=r.nextDouble()*1.8-.9;
            }
        }
        for (int i=0;i<380;i++) {
            double x=r.nextInt(WORLD_W),y=r.nextInt(WORLD_H),rad=15+r.nextInt(75);
            boolean dark=r.nextBoolean();
            for (int j=0;j<8;j++) disk(x+r.nextGaussian()*rad*.33,y+r.nextGaussian()*rad*.33,
                r.nextDouble()*rad,dark ? c("11161a0a") : c("edca9109"));
        }
        for (int i=0;i<8200;i++) {
            double x=r.nextInt(WORLD_W),y=r.nextInt(WORLD_H),s=1+r.nextDouble()*5;
            box(x+1,y+1,s,s*.62,seam); box(x,y,s,s*.53,r.nextBoolean()?dust:seam);
            if (i%35==0) for (int j=0;j<13;j++) {
                double a=x+r.nextGaussian()*8;
                rule(a,y,a+r.nextGaussian()*5,y-r.nextInt(18),j%2==0?c("252b1da8"):c("bda45280"),2);
            }
        }
        for (Wall w:walls) {
            box(w.x+10,w.y+16,w.w+4,w.h,SHADOW);
            frame(w.x-2,w.y-2,w.w+4,w.h+4,seam,8);
        }
        for (Wall w:walls) scenery(w,r);
        frame(16,16,WORLD_W-32,WORLD_H-32,INK,32);
        frame(31,31,WORLD_W-62,WORLD_H-62,c("aa9164"),3);
        for (int x=0;x<WORLD_W;x+=64) { stripe(x,13,52,GOLD); stripe(x,WORLD_H-22,52,GOLD); }
        for (int y=0;y<WORLD_H;y+=46) { box(11,y,9,24,GOLD); box(WORLD_W-20,y,9,24,GOLD); }
        g=original;
        return map.snapshot(null,null);
    }

    void scenery(Wall w,Random r) {
        g.save();
        g.translate(w.x,w.y);
        int a=w.w,b=w.h;
        if (b>a) { g.translate(a,0); g.rotate(90); a=w.h; b=w.w; }
        box(0,0,a,b,INK);
        Color light=c("fffbc85c"), dark=c("08121480"), rust=c("a15133");
        if (w.kind==0) {
            int n=a/2,m=b/2;
            for (int x=1;x<a;x+=n) for (int y=1;y<b;y+=m) {
                box(x+1,y+1,n-4,m-4,c("816245"));
                box(x+6,y+6,n-14,m-14,c("493b2b"));
                for (int i=7;i<m-9;i+=7) box(x+6,y+i,n-14,5,c("735134"));
                rule(x+5,y+5,x+n-7,y+m-7,c("b28a54"),5);
                rule(x+5,y+m-7,x+n-7,y+5,c("b28a54"),5);
                frame(x+2,y+2,n-6,m-6,light,2);
                box(x+7,y+6,9,5,WHITE);
            }
        } else if (w.kind==1) {
            box(2,3,a-4,b-6,c("66675e"));
            for (int x=3;x<a-4;x+=32) {
                box(x,8,30,b-23,c("9c9985"));
                box(x,8,30,4,light);
                box(x+6,17,5,5,dark); box(x+21,17,5,5,dark);
            }
            box(5,b-19,a-10,14,INK); stripe(8,b-16,a-12,GOLD);
        } else if (w.kind==2) {
            Color metal=r.nextBoolean()?rust:c("325965");
            box(3,3,a-6,b-6,metal);
            for (int x=10;x<a-12;x+=12) {
                box(x,10,7,b-20,dark); box(x+7,10,2,b-20,light);
            }
            frame(5,5,a-10,b-10,light,3);
            box(15,15,56,27,metal);
            label("C / 09",19,35,15,WHITE);
            stripe(a-61,b-22,49,WHITE);
        } else if (w.kind==3) {
            box(2,2,a-4,b-4,c("53352a"));
            box(7,5,a-14,b-10,rust);
            box(28,6,93,b-12,c("1c2425"));
            for (int i=0;i<4;i++) {
                int x=(i%2==0)?17:a-39,y=i<2?0:b-9;
                box(x,y,22,9,INK);
            }
            box(45,7,50,b-14,c("8d4c35")); box(47,9,45,b-19,c("ad6849"));
            for (int i=0;i<5;i++) box(a-32,14+i*8,13,4,dark);
            box(a-6,8,4,10,GOLD); box(a-6,b-18,4,10,GOLD);
            rule(98,10,116,51,light,1); rule(114,15,106,28,light,2);
        } else {
            frame(9,9,a-18,b-18,c("686a60"),13);
            disk(a/2,b/2,a*.45,c("363f42"));
            ring(a/2,b/2,a*.42,GREY,3);
            g.save(); g.translate(a/2,b/2);
            for (int j=0;j<12;j++) {
                g.rotate(30); rule(1,4,a*.35,12,c("76827e"),a*.078);
            }
            disk(0,0,19,INK); ring(0,0,13,GOLD,4);
            g.restore();
            for (int i=10;i<a-10;i+=10) box(i,8,3,b-16,dark);
            stripe(4,4,46,GOLD); stripe(a-50,b-14,46,GOLD);
        }
        for (int i=0;i<a*b/36;i++) {
            double x=r.nextInt(a-5),y=r.nextInt(b-3);
            box(x,y,r.nextInt(5)+1,r.nextInt(3)+1,r.nextBoolean()?dark:light);
        }
        frame(1,1,a-2,b-2,INK,2); box(2,2,a-4,2,light);
        g.restore();
    }

    @Override public void draw() {
        if (screen==HOME) { welcome(); return; }
        box(0,0,W,H,INK);
        g.save();
        double sx=round(shake*sin(timer*147)), sy=round(shake*cos(timer*192));
        g.translate(sx-round(camX),sy-round(camY));
        g.drawImage(ground,0,0);
        for (Fighter f:enemies) if (f.hp<=0) {
            disk(f.x,f.y,22,c("17130e65"));
            if (f.kit) {
                box(f.x-15,f.y-12,30,24,INK);
                frame(f.x-15,f.y-12,30,24,TEAL,2);
                cross(f.x,f.y,16,TEAL);
            } else {
                rule(f.x-5,f.y-5,f.x+5,f.y+5,EDGE,3);
                rule(f.x-5,f.y+5,f.x+5,f.y-5,EDGE,3);
            }
        }
        for (Fighter f:enemies) if (f.hp>0) renderFighter(f);
        renderFighter(player);
        for (Shot b:shots) {
            double tail=min(b.traveled,b.friendly?24:17);
            Color col=b.friendly ? GOLD : RED;
            rule(b.x-b.dx*tail,b.y-b.dy*tail,b.x,b.y,col,4);
            rule(b.x-b.dx*tail*.64,b.y-b.dy*tail*.64,b.x,b.y,WHITE,1.7);
            disk(b.x,b.y,b.friendly?2.4:4.2,WHITE);
        }
        for (Spark p:sparks)
            rule(p.x,p.y,p.x-p.vx*.04,p.y-p.vy*.04,p.color,3*p.time/p.life+.3);
        g.restore();
        ash(timer,52);
        g.setFill(vignette); g.fillRect(0,0,W,H);
        if (player.hurt>0) {
            g.setGlobalAlpha(player.hurt/.32);
            g.setFill(damageTint); g.fillRect(0,0,W,H);
            g.save(); g.translate(player.x-camX,player.y-camY);
            g.rotate(toDegrees(lastHit)); chevron(80,0,11,RED); g.restore();
            g.setGlobalAlpha(1);
        }
        g.save(); hud(); g.restore();
        if (screen==LIVE) reticle();
        else results();
    }
    final RadialGradient vignette=new RadialGradient(0,0,.5,.5,.69,true,CycleMethod.NO_CYCLE,
        new Stop(0,Color.TRANSPARENT),new Stop(.58,Color.TRANSPARENT),new Stop(1,c("00050991")));
    final RadialGradient damageTint=new RadialGradient(0,0,.5,.5,.67,true,CycleMethod.NO_CYCLE,
        new Stop(0,Color.TRANSPARENT),new Stop(.52,Color.TRANSPARENT),new Stop(1,c("d82e15dc")));
    void ash(double t,int n) {
        for (int i=1;i<=n;i++) {
            double x=((i*391+t*(18+i%33))%(W+32))-16;
            double y=H+10-((i*157+t*(10+i%24))%(H+30))+sin(t*2+i)*6;
            rule(x,y,x+i%5+1,y-i%3,i%4==0 ? GOLD : c("ffd89670"),i%2+1);
        }
    }
    void chevron(double x,double y,double n,Color col) {
        rule(x-n,y-n,x,y,col,3); rule(x,y,x-n,y+n,col,3);
    }
    void cross(double x,double y,double n,Color col) {
        box(x-n/2,y-n/6,n,n/3,col); box(x-n/6,y-n/2,n/3,n,col);
    }
    void renderFighter(Fighter f) {
        if (f.x<camX-72 || f.y<camY-72 || f.x>camX+W+72 || f.y>camY+H+72) return;
        boolean mine=f==player;
        Color accent=mine?TEAL:RED;
        Color cloth=mine?c("468477"):c("a44732");
        Color armor=mine?c("274842"):c("552c28");
        double leg=sin(f.stride)*6;
        disk(f.x+4,f.y+7,21,SHADOW);
        g.save(); g.translate(f.x,f.y); g.rotate(toDegrees(f.angle));
        // Boots, field pack, shoulder plates and gloved hands.
        box(-14+leg,-13,17,10,INK); box(-14-leg,3,17,10,INK);
        box(-20,-12,17,24,INK); box(-18,-10,12,20,armor);
        disk(-2,0,17,INK);
        for (int side=-1;side<=1;side+=2) {
            disk(-1,side*14,10,INK); disk(-1,side*14,8,cloth);
            box(-7,side*14-2,6,4,accent);
            rule(3,side*14,side==1?13:22,side*4,INK,10);
            rule(3,side*14,side==1?13:22,side*4,armor,6);
            disk(side==1?14:21,side*4,5,c("c09d76"));
        }
        // Trim the weapon at solid cover so its muzzle agrees with collision geometry.
        double barrel=mine && gun==1?34:42;
        double length=min(barrel,coverDistance(f.x,f.y,cos(f.angle),sin(f.angle),2));
        double recoil=f.flash*64;
        box(3,-4,min(25,length-3),9,INK);
        box(5,-2,max(1,length-5-recoil),5,INK);
        box(9,-3,min(16,length-9),3,mine && gun==2?GOLD:GREY);
        if (length>32) {
            box(length-6-recoil,-3,6,7,INK);
            box(14,-4,5,9,c("434a49"));
        }
        if (f.flash>0 && length>=barrel) {
            disk(length+2,0,11,c("ff912985"));
            rule(length-2,0,length+13,0,GOLD,6);
            rule(length,0,length+8,0,WHITE,3);
        }
        disk(-3,0,13,INK); disk(-4,0,10,armor); disk(-5,-1,8,cloth);
        box(2,-8,6,16,INK); box(5,-6,2,12,accent);
        box(-10,-5,4,10,armor);
        if (f.hurt>.21) disk(-3,0,13,c("fff3d8b0"));
        g.restore();
        if (mine) {
            ring(f.x,f.y,29,c("79fbe598"),1.7);
            if (reload>0) {
                box(f.x-31,f.y+36,62,6,INK);
                box(f.x-30,f.y+37,60*(1-reload/LOAD[gun]),4,GOLD);
            }
        } else {
            box(f.x-20,f.y-36,40,6,INK);
            box(f.x-19,f.y-35,38.0*f.hp/f.maxHp,4,RED);
            if (f.exposed>0 && f.cool<.21) disk(f.x,f.y-42,3,GOLD);
        }
    }
    void reticle() {
        double x=mouseX(), y=mouseY(), gap=gun==2?14:gun==1?10:7;
        gap+=max(0,player.cool)*9;
        g.save(); g.translate(x,y);
        for (int i=0;i<4;i++) {
            g.rotate(90);
            rule(gap,0,gap+9,0,INK,4); rule(gap,0,gap+8,0,WHITE,2);
            if (hitMark>0) rule(5,5,11,11,GOLD,2.5);
        }
        disk(0,0,2,WHITE); g.restore();
    }
    static String two(int n) { return (n<10?"0":"")+n; }
    static String timeText(double seconds) {
        int t=(int)(seconds*100);
        return two(t/6000)+":"+two(t/100%60)+"."+two(t%100);
    }
    // Fade each panel independently so no combatant is concealed at the screen edges.
    boolean underPanel(Fighter f,double x,double y,double w,double h) {
        double a=f.x-camX, b=f.y-camY;
        return a>x-30 && a<x+w+30 && b>y-30 && b<y+h+40;
    }
    void panelAlpha(double x,double y,double w,double h) {
        boolean occupied=underPanel(player,x,y,w,h);
        for (Fighter f:enemies) {
            if ((f.hp>0 || f.kit) && underPanel(f,x,y,w,h)) { occupied=true; break; }
        }
        g.setGlobalAlpha(occupied ? .2 : 1);
    }
    void hud() {
        panelAlpha(24,22,249,69);
        box(24,22,249,69,PANEL);
        box(24,22,4,69,GOLD);
        label("0"+(level+1)+"   /   "+MAP[level].toUpperCase(java.util.Locale.ROOT),42,48,16,WHITE);
        label(MODE[level]+"    //    "+(enemies.size()-kills)+" HOSTILES",42,74,14,GOLD);
        panelAlpha(540,22,200,60);
        box(540,22,200,60,PANEL);
        center("RUN TIME",640,40,11,GREY);
        center(timeText(timer),640,70,27,WHITE);

        double x=W-204,y=32, scale=172.0/WORLD_W;
        panelAlpha(x-9,y-9,190,126);
        box(x-9,y-9,190,126,PANEL);
        box(x,y,172,WORLD_H*scale,c("293333"));
        for (Wall w:walls) box(x+w.x*scale,y+w.y*scale,w.w*scale,w.h*scale,c("74817b"));
        frame(x+camX*scale,y+camY*scale,W*scale,H*scale,EDGE,1);
        for (Fighter f:enemies) {
            if (f.hp>0) disk(x+f.x*scale,y+f.y*scale,2.9,RED);
            else if (f.kit) cross(x+f.x*scale,y+f.y*scale,6,TEAL);
        }
        disk(x+player.x*scale,y+player.y*scale,4,TEAL);
        rule(x+player.x*scale,y+player.y*scale,x+player.x*scale+8*cos(player.angle),
             y+player.y*scale+8*sin(player.angle),TEAL,2);

        Color hp=player.hp>30?TEAL:RED;
        panelAlpha(24,621,280,75);
        box(24,621,280,75,PANEL);
        cross(50,647,18,hp);
        label("HEALTH",71,652,15,GREY);
        label(""+player.hp,226,655,23,WHITE);
        for (int i=0;i<10;i++) {
            box(43+24*i,666,21,12,c("35403f"));
            box(43+24*i,666,21*clamp((player.hp-i*10)/10.0,0,1),12,hp);
        }
        panelAlpha(W-283,621,259,75);
        box(W-283,621,259,75,PANEL);
        label(WEAPON[gun],W-265,649,18,WHITE);
        label(reload>0 ? "RELOADING" : "R   /   RELOAD",W-265,676,13,GOLD);
        label(two(ammo),W-139,673,38,ammo<=5?GOLD:WHITE);
        label("/ "+MAG[gun],W-79,672,16,GREY);
        g.setGlobalAlpha(1);
        if (notifyTime>0) {
            panelAlpha(525,575,230,38);
            box(525,575,230,38,PANEL); center("MED KIT    +"+healed+" HP",640,601,16,TEAL);
        }
        if (timer<3 && screen==LIVE) {
            panelAlpha(502,649,276,38);
            box(502,649,276,38,PANEL);
            center("Eliminate all raiders",640,674,15,WHITE);
        }
    }

    // Menu gun silhouettes, drawn in local coordinates for easy reuse.
    void weaponArt(int id,double x,double y,Color col,Color cut) {
        g.save(); g.translate(x,y);
        if (id==1) g.scale(.81,.95);
        box(-63,-9,6,19,col);
        rule(-60,-6,-31,-6,col,5);
        rule(-60,7,-32,-4,col,4);
        if (id!=1) {
            box(-58,-6,19,10,col);
            rule(-60,6,-40,-2,col,6);
        }
        box(-35,-10,45,15,col);
        rule(-22,3,-28,18,col,8);
        box(-23,8,15,2,col); box(-10,4,2,5,col);
        box(-27,-13,30,4,col);
        if (id!=2) {
            box(-21,-18,16,6,col); box(-18,-16,8,3,cut);
            rule(-2,2,id==1?-3:1,18,col,10);
            if (id==0) rule(1,17,5,24,col,10);
            box(7,-10,26,11,col);
            for (int i=10;i<31;i+=5) box(i,-8,2,5,cut);
            box(29,-14,3,8,col);
            box(31,-7,id==0?26:15,4,col);
            box(id==0?54:41,-9,9,7,col);
        } else {
            box(4,-10,61,5,col); box(8,-4,49,4,col); box(15,-2,27,8,col);
            for (int i=18;i<42;i+=4) box(i,0,2,5,cut);
            box(60,-13,3,4,col);
        }
        box(-30,-7,14,2,cut); disk(-15,0,1.5,cut);
        g.restore();
    }
    void choice(double x,double y,double w,double h,boolean selected) {
        boolean hover=over(x,y,w,h);
        box(x,y,w,h,selected?c("392e1def"):hover?c("273539f5"):PANEL);
        frame(x+.5,y+.5,w-1,h-1,selected?GOLD:hover?WHITE:EDGE,selected?2:1);
        if (selected) { box(x,y,24,5,GOLD); box(x,y,5,16,GOLD); }
    }
    void button(double x,double y,double w,double h,String value,boolean primary) {
        boolean hover=over(x,y,w,h);
        box(x,y,w,h,primary ? (hover?WHITE:GOLD) : (hover?c("334044"):PANEL));
        if (!primary) frame(x+.5,y+.5,w-1,h-1,hover?GOLD:EDGE,1);
        center(value,x+w/2,y+h/2+6,primary?19:16,primary?INK:WHITE);
    }
    void welcome() {
        box(0,0,W,H,INK);
        if (poster!=null) g.drawImage(poster,0,0,W,H);
        g.setFill(new javafx.scene.paint.LinearGradient(0,0,1,0,true,CycleMethod.NO_CYCLE,
            new Stop(0,c("071013b4")),new Stop(.41,c("09101385")),new Stop(.65,Color.TRANSPARENT)));
        g.fillRect(0,0,W,H);
        ash(clock,80);
        stripe(58,51,49,GOLD);
        label("S E C T O R   0 9     /     S U R V I V A L",121,61,14,GOLD);
        titleText("ASHFALL",54,158,108,.89,WHITE);
        rule(60,179,572,179,EDGE,1);
        label("01    SELECT WEAPON",60,211,15,GOLD);
        label("02    SELECT SECTOR",60,375,15,GOLD);
        for (int i=0;i<3;i++) {
            int x=60+174*i;
            choice(x,228,164,108,i==gun);
            weaponArt(i,x+82,257,gun==i?GOLD:WHITE,INK);
            center(WEAPON[i],x+82,303,16,WHITE);
            center(ROLE[i]+"  /  "+MAG[i],x+82,323,13,GREY);
            choice(x,391,164,86,i==level);
            center(MODE[i],x+82,416,13,i==level?GOLD:GREY);
            center(MAP[i],x+82,440,17,WHITE);
            center(SPAWNS[i].length+" raiders",x+82,461,13,GREY);
        }
        if (best[level]>0) label("BEST    "+timeText(best[level]),415,375,14,WHITE);
        button(60,520,512,62,"D E P L O Y",true);
        chevron(533,551,8,INK); chevron(543,551,8,INK);
        label("WASD   Move      /      Mouse   Aim      /      Left click   Fire",60,625,15,WHITE);
        label("R   Reload       /       ESC   Pause       /       M   Audio",60,654,15,GREY);
        box(1100,30,132,38,PANEL);
        center(muted?"AUDIO   OFF":"AUDIO   ON",1166,55,14,over(1100,30,132,38)?GOLD:WHITE);
    }
    void results() {
        boolean paused=screen==PAUSED, won=screen==WON, next=won && level<2;
        Color col=paused?GOLD:won?TEAL:RED;
        box(0,0,W,H,c("03090cc4"));
        box(410,140,460,445,c("10181af9"));
        box(410,140,460,5,col);
        center("S E C T O R   0"+(level+1)+"    /    "+MODE[level],640,189,14,col);
        center(paused?"PAUSED":won?"SECTOR CLEAR":"DEFEATED",640,250,45,WHITE);
        center(MAP[level]+"    /    "+WEAPON[gun],640,284,17,GREY);
        rule(462,305,818,305,EDGE,1);
        center(kills+" / "+enemies.size()+" DOWN       "+timeText(timer),640,343,20,WHITE);
        button(462,376,356,50,paused?"RESUME":next?"NEXT SECTOR":"RESTART",true);
        button(462,438,356,46,paused||next?"RESTART":"HOME",false);
        if (paused||next) button(462,496,356,46,"HOME",false);
        else center(won?"All sectors available in the menu":"Change your loadout on the home screen",640,523,14,GREY);
        center(muted?"M   /   AUDIO OFF":"M   /   AUDIO ON",640,568,12,GREY);
    }
}
