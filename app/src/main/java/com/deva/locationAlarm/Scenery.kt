package com.deva.locationAlarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

@Composable
fun RailJourney(night: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().aspectRatio(2.1f)) {
        val ink = Color(0xff133a32)
        val paper = Color(0xfffff1ce)
        val orange = Color(0xffff713b)
        val pine = if(night) Color(0xff123a36) else Color(0xff21584d)
        val hill = if(night) Color(0xff29514c) else Color(0xff649784)
        val peak = if(night) Color(0xff386260) else Color(0xffb8cbb1)
        fun shape(c: Color, block: Path.()->Unit) = drawPath(Path().apply(block),c)
        fun rect(c:Color,x:Float,y:Float,w:Float,h:Float) = drawRect(c,Offset(x,y),Size(w,h))
        fun pill(c:Color,x:Float,y:Float,w:Float,h:Float,r:Float) =
            drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r))
        fun stroke(c:Color,x:Float,y:Float,x1:Float,y1:Float,w:Float) =
            drawLine(c, Offset(x,y),Offset(x1,y1),w,StrokeCap.Round)
        fun tree(x:Float,ground:Float,height:Float,c:Color) {
            rect(c,x-height*.023f,ground-height*.42f,height*.046f,height*.42f)
            for(i in 0..2) {
                val y=ground-height+i*height*.18f
                val w=height*(.115f+i*.036f)
                shape(c){moveTo(x,y);lineTo(x+w,y+height*.51f);lineTo(x-w,y+height*.51f);close()}
            }
        }
        clipRect {
            scale(size.width/420f,size.height/200f,Offset.Zero) {
                rect(if(night) Color(0xff1b353e) else Color(0xffffe4bc),0f,0f,420f,200f)
                drawCircle(if(night) paper else Color(0xffff9861),35f,Offset(296f,61f))
                if(night) {
                    drawCircle(Color(0xff1b353e),31f,Offset(282f,48f))
                    for(i in 1..27) drawCircle(paper,if(i%3==0) 1f else .6f,Offset(i*61f%419,i*23f%79))
                } else {
                    pill(paper,12f,44f,104f,6f,3f)
                    pill(paper,39f,39f,45f,9f,4f)
                    pill(paper,317f,50f,79f,5f,3f)
                    pill(paper,330f,46f,39f,7f,4f)
                }
                for((x,y) in listOf(188f to 33f,203f to 24f,214f to 41f)){
                    stroke(ink,x-4,y-2,x,y+1,1.4f);stroke(ink,x,y+1,x+5,y-2,1.4f)
                }
                shape(peak){
                    moveTo(0f,88f);lineTo(75f,59f);lineTo(119f,84f);lineTo(163f,53f)
                    lineTo(249f,98f);lineTo(339f,63f);lineTo(367f,72f);lineTo(420f,44f)
                    lineTo(420f,200f);lineTo(0f,200f);close()
                }
                shape(hill){
                    moveTo(0f,75f);cubicTo(74f,56f,137f,125f,235f,112f)
                    cubicTo(325f,99f,358f,69f,420f,74f);lineTo(420f,200f);lineTo(0f,200f);close()
                }
                shape(pine){
                    moveTo(0f,77f);cubicTo(62f,87f,82f,119f,181f,137f)
                    cubicTo(302f,142f,369f,90f,420f,85f);lineTo(420f,200f);lineTo(0f,200f);close()
                }
                for(i in 0..26) tree(362f+i*3f,111f,16f+i*1.5f+(i%3)*4f,pine)
                shape(if(night) Color(0xff3d6763) else Color(0xffa5c9b1)){
                    moveTo(71f,200f);lineTo(171f,146f);lineTo(290f,146f);lineTo(366f,200f);close()
                }
                for(i in 0..9) rect(hill,156f+i*47%131,155f+i*13%44,7f+i%4*6f,1.4f)
                for(i in 0..6) {
                    val x=i*64f-9
                    shape(ink){
                        moveTo(x,188f);lineTo(x,130f);lineTo(x+65,130f);lineTo(x+65,188f)
                        lineTo(x+58,188f);lineTo(x+58,169f)
                        cubicTo(x+58,131f,x+7,131f,x+7,169f);lineTo(x+7,188f);close()
                    }
                }
                rect(ink,0f,127f,420f,7f)
                rect(paper,0f,129f,420f,1f)
                for (j in 0..2){
                    val x=67f+j*83
                    rect(ink,x+6,120f,73f,7f)
                    if(j<2) rect(ink,x+78,109f,7f,13f)
                    pill(orange,x,99f,81f,25f,4f)
                    pill(paper,x,99f,81f,6f,3f)
                    rect(paper,x,104f,81f,13f)
                    for(k in 0..5) pill(ink,x+5+k*12,105f,9f,8f,1.5f)
                    rect(Color(0xffc24525),x,121f,81f,2f)
                }
                shape(orange){
                    moveTo(306f,99f);cubicTo(326f,99f,330f,106f,346f,119f)
                    quadraticTo(351f,124f,341f,124f);lineTo(306f,124f);close()
                }
                shape(ink){moveTo(310f,104f);lineTo(326f,104f);lineTo(337f,113f);lineTo(310f,113f);close()}
                rect(paper,338f,117f,5f,2f)
                for(i in 0..14) {
                    tree(i*9f,148f+i*2,84f-i*4f+(i%4)*5f,ink)
                    tree(420f-i*8,150f+i*2,62f-i*3f+(i%3)*8f,ink)
                }
                shape(ink){moveTo(0f,128f);quadraticTo(88f,143f,188f,200f);lineTo(0f,200f);close()}
                shape(ink){moveTo(420f,119f);quadraticTo(342f,151f,235f,200f);lineTo(420f,200f);close()}
                tree(26f,177f,147f,ink);tree(61f,167f,94f,ink);tree(398f,165f,121f,ink);tree(367f,173f,84f,ink)
            }
        }
    }
}
