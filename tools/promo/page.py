# The one screen of the invented "Journal" app, drawn here: something calm to lay the edge panel and the shade over.
import skia, sys, math
F='app/src/main/assets/fonts/'
W,H=1440,3120
def face(f): return skia.Typeface.MakeFromFile(F+f)
s=skia.Surface(W,H); c=s.getCanvas(); c.clear(0xFFF6F1E7)
def P(col,**k): return skia.Paint(AntiAlias=True,Color=col,**k)
# picture: a lake at dawn
top=300; ph=1180; r=skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(80,top,W-160,ph),70,70); c.save(); c.clipRRect(r,True)
c.drawPaint(skia.Paint(Shader=skia.GradientShader.MakeLinear([(0,top),(0,top+ph)],[0xFFFFC98F,0xFFF79A7C,0xFF8C6BB0],[0,.45,1])))
c.drawCircle(1010,top+430,150,P(0xFFFFF1D6))
def hill(y,amp,f,ph0,col):
    b=skia.PathBuilder(); b.moveTo(0,H)
    for x in range(0,W+20,12): b.lineTo(x,y+amp*(math.sin(x*f+ph0)+.45*math.sin(x*f*2.3+ph0*1.7)))
    b.lineTo(W,H); b.close(); c.drawPath(b.detach(),P(col))
hill(top+560,90,.0042,.4,0xFFB9648A); hill(top+680,80,.0058,2.1,0xFF7E4E86); hill(top+790,46,.0075,4.0,0xFF4B3A6E)
c.drawRect(skia.Rect.MakeXYWH(0,top+860,W,400),skia.Paint(Shader=skia.GradientShader.MakeLinear([(0,top+860),(0,top+ph)],[0xFFE58E85,0xFF5B4A84])))
for i,(x,y,w) in enumerate([(890,900,240),(830,950,340),(930,1000,180),(780,1055,420),(880,1110,260)]): c.drawRoundRect(skia.Rect.MakeXYWH(x,top+y,w,12),6,6,P(0xCCFFE9CC))
c.restore()
serif=skia.Font(face('InstrumentSerif-Regular.ttf'),148); c.drawString('The long way',90,1690,serif,P(0xFF2A2130)); c.drawString('round the lake',90,1846,serif,P(0xFF2A2130))
sans=face('InstrumentSans.ttf'); c.drawString('Saturday  \u00b7  6 min read',94,1946,skia.Font(sans,46),P(0xFF8A7C86))
body=skia.Font(sans,54); y=2080
for l in ['We left before the town woke up. The path was','still cold, and every boat on the water kept its','lights on, as if it was waiting for something.','','By the second bridge the fog had lifted, and the','hills came back one by one, first grey, then','purple, then a green that looked freshly made.','','Nobody checked the time after that. There was','bread, there was coffee, and there was the long','way home.']:
    c.drawString(l,94,y,body,P(0xFF4A404E)); y+=82 if l else 46
# app bar
for x in (120,): 
    c.drawLine(x,232,x+34,198,P(0xFF2A2130,StrokeWidth=8,StrokeCap=skia.Paint.kRound_Cap)); c.drawLine(x,232,x+34,266,P(0xFF2A2130,StrokeWidth=8,StrokeCap=skia.Paint.kRound_Cap))
c.drawString('Journal',200,250,skia.Font(sans,54),P(0xFF2A2130))
s.makeImageSnapshot().save(sys.argv[1],skia.kPNG)
