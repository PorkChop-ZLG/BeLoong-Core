package com.zonlong.beloong.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.FormattedCharSequence;
import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 半圆端帽按行绘制，右侧渐隐与按钮高度无关。 */
@OnlyIn(Dist.CLIENT)
public class NpcDialogueOptionButton extends AbstractWidget {
    private final Runnable onPress;
    private final String kind;
    private final boolean read;
    private float hover;
    private List<FormattedCharSequence> rows;

    void rows(List<FormattedCharSequence> rows) { this.rows = rows; }

    NpcDialogueOptionButton(int x, int y, int width, int height, Component label,
                            String kind, boolean read, Runnable onPress) {
        super(x,y,width,height,label);
        this.onPress = onPress;
        this.kind = kind;
        this.read = read;
    }

    void tickHover() {
        hover = Mth.approach(hover, isHoveredOrFocused() ? 1.0F : 0.0F, 0.25F);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int x = getX() + Math.round(hover * 2);
        int y = getY();
        band(g,x,y,getWidth(),getHeight(),hover,1);
        int ink = read && hover < .5f ? 0xffa8a9ad : 0xfffdfbf3;
        icon(g,x+12,y+getHeight()/2,kind,kind.equals("story") ? 0xffffd777 : ink);
        var lines = rows == null ? font.split(getMessage(),getWidth()-34) : rows;
        int row = y+(getHeight()-lines.size()*11)/2+2;
        for (var line : lines) {
            g.drawString(font,line,x+24,row,ink,true);
            row += 11;
        }
    }

    static void band(GuiGraphics g,int x,int y,int w,int h,float hover,float alpha) {
        int radius = Math.min(12,h/2);
        int color = FastColor.ARGB32.lerp(hover,0xc01b202a,0xe3b9863a);
        int rgb = color & 0xffffff;
        int opacity = (int)((color >>> 24)*alpha);
        int solid = Math.max(radius+1,w*3/4);
        for (int row=0; row<h; row++) {
            double dy = Math.max(0,Math.abs(row+.5-h*.5)-(h*.5-radius));
            int inset = radius - (int)Math.round(Math.sqrt(Math.max(0,radius*radius-dy*dy)));
            g.fill(x+inset,y+row,x+solid,y+row+1,(opacity<<24)|rgb);
            if (hover > 0) {
                int edge = (int)(hover*180)<<24 | 0xffe7aa;
                g.fill(x+inset,y+row,x+(row==0 || row==h-1 ? solid : inset+1),y+row+1,edge);
            }
        }
        for (int i=solid; i<w; i++) {
            int a = opacity*(w-i)/(w-solid);
            g.fill(x+i,y,x+i+1,y+h,(a<<24)|rgb);
        }
    }

    /** 手工像素图标按两倍密度绘制，留出透明负形。 */
    static void icon(GuiGraphics g,int x,int y,String kind,int ink) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale(.5f,.5f,1);
        switch (kind) {
            case "story" -> {
                for (int i=-10;i<=10;i++) {
                    int a = 10-Math.abs(i);
                    int b = Math.max(0,a-3);
                    g.fill(-a,i,1-b,i+1,ink);
                    g.fill(b,i,a+1,i+1,ink);
                }
                g.fill(-1,-4,2,2,ink);
                g.fill(-1,3,2,5,ink);
            }
            case "leave", "back" -> {
                if (kind.equals("leave")) {
                    g.fill(-9,-8,-7,9,ink);
                    g.fill(-7,-8,1,-6,ink);
                    g.fill(-7,7,1,9,ink);
                } else pose.scale(-1,1,1);
                g.fill(-4,-1,9,2,ink);
                for (int i=0;i<6;i++) {
                    g.fill(7-i,-i,10-i,1-i,ink);
                    g.fill(7-i,i,10-i,i+1,ink);
                }
            }
            case "shop" -> {
                g.fill(-8,-5,9,8,ink);
                g.fill(-4,-9,5,-7,ink);
                g.fill(-5,-8,-3,-4,ink);
                g.fill(3,-8,5,-4,ink);
            }
            default -> {
                for (int row=-8;row<=6;row++) {
                    int a = (int)Math.round(10.5*Math.sqrt(1-Math.pow((row+1)/7.7,2)));
                    if (row>=-2 && row<=0) {
                        g.fill(-a,row,-6,row+1,ink);
                        g.fill(-3,row,-1,row+1,ink);
                        g.fill(2,row,4,row+1,ink);
                        g.fill(7,row,a+1,row+1,ink);
                    } else g.fill(-a,row,a+1,row+1,ink);
                }
                for (int i=0;i<5;i++) g.fill(-6,5+i,1-i,6+i,ink);
            }
        }
        pose.popPose();
    }

    @Override
    public void onClick(double x, double y) { onPress.run(); }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE,getMessage());
    }
}
