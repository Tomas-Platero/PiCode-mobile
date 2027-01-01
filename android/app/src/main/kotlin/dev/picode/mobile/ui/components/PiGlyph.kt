package dev.picode.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Monochrome line icons in the same hand as the bottom bar: 24-unit grid, round 1.8 width strokes. */
enum class PiGlyph {
  Back,
  ChevronRight,
  ChevronDown,
  ChevronUp,
  Close,
  Check,
  Copy,
  Plus,
  Image,
  File,
  Sparkle,
  Clock,
  Mic,
  Stop,
  Info,
  Warning,
  Error,
  Plug,
  Bulb,
  Terminal,
  Book,
  FilePlus,
  Pencil,
  Search,
  Folder,
  Workspace,
  Cube,
  Shield,
  List,
  Calendar,
  Bug,
  Compact,
  Bell,
  Moon,
  Sun,
  Monitor,
  External,
  Cards,
  Chat,
  Pin,
  Camera,
  Lock,
  Library,
  More,
  Share,
  BlankFile,
  Markdown,
  Word,
  Pdf,
  Sheet,
  Slides,
  Globe,
  Video,
  Audio,
}

@Composable
fun PiIcon(glyph: PiGlyph, tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
  Canvas(modifier.size(size)) { drawPiGlyph(glyph, tint) }
}

internal fun DrawScope.drawPiGlyph(glyph: PiGlyph, c: Color) {
  val u = size.minDimension / 24f
  val w = 1.8f * u
  val s = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

  fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), c, style = s)
  fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
    drawLine(c, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = w, cap = StrokeCap.Round)
  fun dot(x: Float, y: Float, r: Float = 1.15f) = drawCircle(c, radius = r * u, center = Offset(x * u, y * u))
  fun ring(x: Float, y: Float, r: Float) = drawCircle(c, radius = r * u, center = Offset(x * u, y * u), style = s)
  fun box(x: Float, y: Float, wd: Float, ht: Float, r: Float) = drawRoundRect(
    color = c,
    topLeft = Offset(x * u, y * u),
    size = Size(wd * u, ht * u),
    cornerRadius = CornerRadius(r * u, r * u),
    style = s,
  )

  /** A sheet of paper with a folded corner. */
  fun page() = path {
    moveTo(6f * u, 3f * u); lineTo(14f * u, 3f * u); lineTo(19f * u, 8f * u); lineTo(19f * u, 20f * u)
    quadraticTo(19f * u, 21f * u, 18f * u, 21f * u); lineTo(6f * u, 21f * u)
    quadraticTo(5f * u, 21f * u, 5f * u, 20f * u); lineTo(5f * u, 4f * u); quadraticTo(5f * u, 3f * u, 6f * u, 3f * u); close()
    moveTo(14f * u, 3f * u); lineTo(14f * u, 8f * u); lineTo(19f * u, 8f * u)
  }

  when (glyph) {
    PiGlyph.Back -> path { moveTo(15f * u, 5f * u); lineTo(8f * u, 12f * u); lineTo(15f * u, 19f * u) }
    PiGlyph.ChevronRight -> path { moveTo(9f * u, 5f * u); lineTo(16f * u, 12f * u); lineTo(9f * u, 19f * u) }
    PiGlyph.ChevronDown -> path { moveTo(5f * u, 9f * u); lineTo(12f * u, 16f * u); lineTo(19f * u, 9f * u) }
    PiGlyph.ChevronUp -> path { moveTo(5f * u, 15f * u); lineTo(12f * u, 8f * u); lineTo(19f * u, 15f * u) }
    PiGlyph.Close -> {
      line(6f, 6f, 18f, 18f)
      line(18f, 6f, 6f, 18f)
    }
    PiGlyph.Check -> path {
      moveTo(5f * u, 12.5f * u); lineTo(10f * u, 17.5f * u); lineTo(19f * u, 7f * u)
    }
    PiGlyph.Copy -> {
      path {
        moveTo(15f * u, 5f * u); lineTo(7f * u, 5f * u); quadraticTo(5f * u, 5f * u, 5f * u, 7f * u); lineTo(5f * u, 15f * u)
      }
      box(9f, 9f, 11f, 11f, 2f)
    }
    PiGlyph.Plus -> {
      line(12f, 5f, 12f, 19f)
      line(5f, 12f, 19f, 12f)
    }
    PiGlyph.Image -> {
      box(3f, 5f, 18f, 14f, 2.5f)
      ring(8f, 9.8f, 1.5f)
      path {
        moveTo(4.5f * u, 16.5f * u); lineTo(9.5f * u, 11f * u); lineTo(13f * u, 14.5f * u)
        lineTo(15.5f * u, 12f * u); lineTo(19.5f * u, 16.5f * u)
      }
    }
    PiGlyph.File -> {
      page()
      line(8.5f, 13f, 15.5f, 13f)
      line(8.5f, 17f, 13f, 17f)
    }
    PiGlyph.Sparkle -> {
      path {
        moveTo(10f * u, 3.5f * u)
        quadraticTo(10.9f * u, 9.1f * u, 16.5f * u, 10f * u)
        quadraticTo(10.9f * u, 10.9f * u, 10f * u, 16.5f * u)
        quadraticTo(9.1f * u, 10.9f * u, 3.5f * u, 10f * u)
        quadraticTo(9.1f * u, 9.1f * u, 10f * u, 3.5f * u)
        close()
      }
      path {
        moveTo(18.2f * u, 13f * u)
        quadraticTo(18.6f * u, 15.6f * u, 21f * u, 16f * u)
        quadraticTo(18.6f * u, 16.4f * u, 18.2f * u, 19f * u)
        quadraticTo(17.8f * u, 16.4f * u, 15.4f * u, 16f * u)
        quadraticTo(17.8f * u, 15.6f * u, 18.2f * u, 13f * u)
        close()
      }
    }
    PiGlyph.Clock -> {
      ring(12f, 12f, 8.2f)
      line(12f, 7.2f, 12f, 12f)
      line(12f, 12f, 15.4f, 14f)
    }
    PiGlyph.Mic -> {
      box(9f, 3f, 6f, 10.5f, 3f)
      drawArc(
        color = c,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(5.5f * u, 7.5f * u),
        size = Size(13f * u, 10f * u),
        style = s,
      )
      line(12f, 17.5f, 12f, 21f)
      line(8.5f, 21f, 15.5f, 21f)
    }
    PiGlyph.Stop -> drawRoundRect(
      color = c,
      topLeft = Offset(7f * u, 7f * u),
      size = Size(10f * u, 10f * u),
      cornerRadius = CornerRadius(2.5f * u, 2.5f * u),
    )
    PiGlyph.Info -> {
      ring(12f, 12f, 8.2f)
      dot(12f, 7.9f, 1.05f)
      line(12f, 11f, 12f, 16.2f)
    }
    PiGlyph.Warning -> {
      path {
        moveTo(12f * u, 3.6f * u); lineTo(21f * u, 19.4f * u); lineTo(3f * u, 19.4f * u); close()
      }
      line(12f, 9.4f, 12f, 14f)
      dot(12f, 16.9f, 1.05f)
    }
    PiGlyph.Error -> {
      ring(12f, 12f, 8.2f)
      line(9.2f, 9.2f, 14.8f, 14.8f)
      line(14.8f, 9.2f, 9.2f, 14.8f)
    }
    PiGlyph.Plug -> {
      box(8f, 7.5f, 8f, 8f, 2f)
      line(10f, 3.5f, 10f, 7.5f)
      line(14f, 3.5f, 14f, 7.5f)
      line(12f, 15.5f, 12f, 20.5f)
    }
    PiGlyph.Bulb -> {
      path {
        moveTo(9f * u, 17f * u); lineTo(9f * u, 15.5f * u)
        cubicTo(6.5f * u, 14f * u, 5.5f * u, 11.5f * u, 6f * u, 9f * u)
        cubicTo(6.6f * u, 5.8f * u, 9.5f * u, 4f * u, 12f * u, 4f * u)
        cubicTo(14.5f * u, 4f * u, 17.4f * u, 5.8f * u, 18f * u, 9f * u)
        cubicTo(18.5f * u, 11.5f * u, 17.5f * u, 14f * u, 15f * u, 15.5f * u)
        lineTo(15f * u, 17f * u); close()
      }
      line(9.5f, 20f, 14.5f, 20f)
    }
    PiGlyph.Terminal -> {
      box(3f, 4f, 18f, 16f, 3f)
      path { moveTo(7f * u, 9.5f * u); lineTo(10.5f * u, 12.5f * u); lineTo(7f * u, 15.5f * u) }
      line(12.5f, 15.5f, 16.5f, 15.5f)
    }
    PiGlyph.Book -> {
      path {
        moveTo(12f * u, 6.5f * u)
        cubicTo(10.2f * u, 5.1f * u, 7f * u, 4.6f * u, 4f * u, 5.2f * u)
        lineTo(4f * u, 18f * u)
        cubicTo(7f * u, 17.4f * u, 10.2f * u, 17.9f * u, 12f * u, 19.2f * u)
        cubicTo(13.8f * u, 17.9f * u, 17f * u, 17.4f * u, 20f * u, 18f * u)
        lineTo(20f * u, 5.2f * u)
        cubicTo(17f * u, 4.6f * u, 13.8f * u, 5.1f * u, 12f * u, 6.5f * u); close()
      }
      line(12f, 6.5f, 12f, 19.2f)
    }
    PiGlyph.FilePlus -> {
      path {
        moveTo(6f * u, 3f * u); lineTo(14f * u, 3f * u); lineTo(19f * u, 8f * u); lineTo(19f * u, 20f * u)
        quadraticTo(19f * u, 21f * u, 18f * u, 21f * u); lineTo(6f * u, 21f * u)
        quadraticTo(5f * u, 21f * u, 5f * u, 20f * u); lineTo(5f * u, 4f * u); quadraticTo(5f * u, 3f * u, 6f * u, 3f * u); close()
        moveTo(14f * u, 3f * u); lineTo(14f * u, 8f * u); lineTo(19f * u, 8f * u)
      }
      line(12f, 11.5f, 12f, 17.5f)
      line(9f, 14.5f, 15f, 14.5f)
    }
    PiGlyph.Pencil -> {
      path {
        moveTo(4f * u, 20f * u); lineTo(4.8f * u, 15.8f * u); lineTo(16.3f * u, 4.3f * u)
        lineTo(19.7f * u, 7.7f * u); lineTo(8.2f * u, 19.2f * u); close()
      }
      line(14f, 6.6f, 17.4f, 10f)
    }
    PiGlyph.Search -> {
      ring(10.5f, 10.5f, 6.2f)
      line(15.2f, 15.2f, 20.5f, 20.5f)
    }
    PiGlyph.Folder -> path {
      moveTo(3f * u, 18f * u)
      lineTo(3f * u, 6f * u)
      quadraticTo(3f * u, 4.5f * u, 4.5f * u, 4.5f * u)
      lineTo(9f * u, 4.5f * u)
      lineTo(11.2f * u, 7f * u)
      lineTo(19.5f * u, 7f * u)
      quadraticTo(21f * u, 7f * u, 21f * u, 8.5f * u)
      lineTo(21f * u, 18f * u)
      quadraticTo(21f * u, 19.5f * u, 19.5f * u, 19.5f * u)
      lineTo(4.5f * u, 19.5f * u)
      quadraticTo(3f * u, 19.5f * u, 3f * u, 18f * u)
      close()
    }
    PiGlyph.Workspace -> {
      // Two stacked folders: a multi-folder workspace.
      path {
        moveTo(7f * u, 5f * u)
        lineTo(13.5f * u, 5f * u)
        lineTo(15.5f * u, 7f * u)
        lineTo(19f * u, 7f * u)
        quadraticTo(20.5f * u, 7f * u, 20.5f * u, 8.5f * u)
        lineTo(20.5f * u, 12f * u)
      }
      path {
        moveTo(3.5f * u, 18f * u)
        lineTo(3.5f * u, 9.5f * u)
        quadraticTo(3.5f * u, 8f * u, 5f * u, 8f * u)
        lineTo(9f * u, 8f * u)
        lineTo(11f * u, 10.5f * u)
        lineTo(16.5f * u, 10.5f * u)
        quadraticTo(18f * u, 10.5f * u, 18f * u, 12f * u)
        lineTo(18f * u, 18f * u)
        quadraticTo(18f * u, 19.5f * u, 16.5f * u, 19.5f * u)
        lineTo(5f * u, 19.5f * u)
        quadraticTo(3.5f * u, 19.5f * u, 3.5f * u, 18f * u)
        close()
      }
    }
    PiGlyph.Cube -> {
      path {
        moveTo(12f * u, 3f * u); lineTo(21f * u, 7.5f * u); lineTo(21f * u, 16.5f * u)
        lineTo(12f * u, 21f * u); lineTo(3f * u, 16.5f * u); lineTo(3f * u, 7.5f * u); close()
      }
      line(3f, 7.5f, 12f, 12f)
      line(12f, 12f, 21f, 7.5f)
      line(12f, 12f, 12f, 21f)
    }
    PiGlyph.Shield -> path {
      moveTo(12f * u, 3f * u); lineTo(19.2f * u, 5.9f * u); lineTo(19.2f * u, 11.6f * u)
      cubicTo(19.2f * u, 16f * u, 16.3f * u, 19.2f * u, 12f * u, 21f * u)
      cubicTo(7.7f * u, 19.2f * u, 4.8f * u, 16f * u, 4.8f * u, 11.6f * u)
      lineTo(4.8f * u, 5.9f * u); close()
    }
    PiGlyph.Library -> {
      box(3.5f, 4.5f, 4.5f, 15f, 1f)
      box(8f, 7.5f, 4.5f, 12f, 1f)
      path {
        moveTo(14.4f * u, 7.2f * u); lineTo(17.7f * u, 6.3f * u)
        lineTo(20.9f * u, 18.4f * u); lineTo(17.6f * u, 19.3f * u); close()
      }
    }
    PiGlyph.More -> {
      dot(12f, 5.5f, 1.5f)
      dot(12f, 12f, 1.5f)
      dot(12f, 18.5f, 1.5f)
    }
    PiGlyph.Share -> {
      ring(18f, 5.5f, 2.5f)
      ring(6f, 12f, 2.5f)
      ring(18f, 18.5f, 2.5f)
      line(8.3f, 10.8f, 15.7f, 6.8f)
      line(8.3f, 13.2f, 15.7f, 17.2f)
    }
    PiGlyph.BlankFile -> page()
    PiGlyph.Markdown -> {
      box(2f, 5f, 20f, 14f, 2.5f)
      path {
        moveTo(5.8f * u, 15f * u); lineTo(5.8f * u, 9f * u); lineTo(8.4f * u, 12f * u); lineTo(11f * u, 9f * u); lineTo(11f * u, 15f * u)
        moveTo(16f * u, 9f * u); lineTo(16f * u, 15f * u)
        moveTo(13.9f * u, 12.9f * u); lineTo(16f * u, 15f * u); lineTo(18.1f * u, 12.9f * u)
      }
    }
    PiGlyph.Word -> {
      page()
      path { moveTo(8f * u, 11.8f * u); lineTo(9.8f * u, 17f * u); lineTo(12f * u, 12.8f * u); lineTo(14.2f * u, 17f * u); lineTo(16f * u, 11.8f * u) }
    }
    PiGlyph.Pdf -> {
      page()
      drawRect(c, topLeft = Offset(5f * u, 12f * u), size = Size(14f * u, 5f * u))
    }
    PiGlyph.Sheet -> {
      box(3.5f, 4f, 17f, 16f, 2f)
      line(3.5f, 9.3f, 20.5f, 9.3f)
      line(3.5f, 14.7f, 20.5f, 14.7f)
      line(9.5f, 4f, 9.5f, 20f)
    }
    PiGlyph.Slides -> {
      box(3f, 4f, 18f, 12f, 2f)
      line(12f, 16f, 12f, 20f)
      line(8f, 20f, 16f, 20f)
      line(8f, 12.5f, 8f, 10.5f)
      line(12f, 12.5f, 12f, 7.5f)
      line(16f, 12.5f, 16f, 9f)
    }
    PiGlyph.Globe -> {
      ring(12f, 12f, 9f)
      line(3f, 12f, 21f, 12f)
      drawOval(c, topLeft = Offset(8f * u, 3f * u), size = Size(8f * u, 18f * u), style = s)
    }
    PiGlyph.Video -> {
      box(3f, 5f, 18f, 14f, 2.5f)
      path { moveTo(10f * u, 9f * u); lineTo(15f * u, 12f * u); lineTo(10f * u, 15f * u); close() }
    }
    PiGlyph.Audio -> {
      ring(7f, 17.5f, 2.5f)
      ring(17f, 15.5f, 2.5f)
      path { moveTo(9.5f * u, 17.5f * u); lineTo(9.5f * u, 6f * u); lineTo(19.5f * u, 4f * u); lineTo(19.5f * u, 15.5f * u) }
    }
    PiGlyph.List -> {
      dot(5f, 7f, 1.1f)
      dot(5f, 12f, 1.1f)
      dot(5f, 17f, 1.1f)
      line(9f, 7f, 20f, 7f)
      line(9f, 12f, 20f, 12f)
      line(9f, 17f, 20f, 17f)
    }
    PiGlyph.Calendar -> {
      box(3.5f, 5f, 17f, 15f, 2.5f)
      line(8f, 3f, 8f, 7f)
      line(16f, 3f, 16f, 7f)
      line(3.5f, 10f, 20.5f, 10f)
    }
    PiGlyph.Bug -> {
      drawOval(
        color = c,
        topLeft = Offset(7.6f * u, 8.8f * u),
        size = Size(8.8f * u, 10.6f * u),
        style = s,
      )
      ring(12f, 7.4f, 2.4f)
      line(10.4f, 5.6f, 9f, 3.6f)
      line(13.6f, 5.6f, 15f, 3.6f)
      line(7.9f, 11.6f, 4.5f, 10.2f)
      line(7.2f, 14.5f, 3.8f, 14.8f)
      line(7.9f, 17.4f, 4.6f, 19.2f)
      line(16.1f, 11.6f, 19.5f, 10.2f)
      line(16.8f, 14.5f, 20.2f, 14.8f)
      line(16.1f, 17.4f, 19.4f, 19.2f)
      line(12f, 9.8f, 12f, 19f)
    }
    PiGlyph.Compact -> {
      line(3f, 12f, 10f, 12f)
      path { moveTo(7f * u, 9f * u); lineTo(10f * u, 12f * u); lineTo(7f * u, 15f * u) }
      line(21f, 12f, 14f, 12f)
      path { moveTo(17f * u, 9f * u); lineTo(14f * u, 12f * u); lineTo(17f * u, 15f * u) }
    }
    PiGlyph.Bell -> {
      path {
        moveTo(6f * u, 16.5f * u); lineTo(6f * u, 11f * u)
        cubicTo(6f * u, 7.5f * u, 8.5f * u, 5f * u, 12f * u, 5f * u)
        cubicTo(15.5f * u, 5f * u, 18f * u, 7.5f * u, 18f * u, 11f * u)
        lineTo(18f * u, 16.5f * u)
      }
      line(4.2f, 16.5f, 19.8f, 16.5f)
      path { moveTo(10f * u, 20f * u); cubicTo(10.6f * u, 21.2f * u, 13.4f * u, 21.2f * u, 14f * u, 20f * u) }
    }
    PiGlyph.Moon -> drawPath(
      Path().apply {
        moveTo(19.5f * u, 14.5f * u)
        cubicTo(18.2f * u, 15.1f * u, 16.7f * u, 15.4f * u, 15.2f * u, 15.4f * u)
        cubicTo(10.5f * u, 15.4f * u, 6.6f * u, 11.5f * u, 6.6f * u, 6.8f * u)
        cubicTo(6.6f * u, 5.5f * u, 6.9f * u, 4.3f * u, 7.4f * u, 3.2f * u)
        cubicTo(4.2f * u, 4.5f * u, 2f * u, 7.8f * u, 2f * u, 11.4f * u)
        cubicTo(2f * u, 16.7f * u, 6.3f * u, 21f * u, 11.6f * u, 21f * u)
        cubicTo(15.2f * u, 21f * u, 18.5f * u, 18.8f * u, 19.8f * u, 15.6f * u)
        close()
      },
      c,
    )
    PiGlyph.Sun -> {
      ring(12f, 12f, 3.4f)
      for (i in 0 until 8) {
        val angle = i * (kotlin.math.PI / 4)
        val dx = kotlin.math.cos(angle).toFloat()
        val dy = kotlin.math.sin(angle).toFloat()
        line(12f + dx * 6.2f, 12f + dy * 6.2f, 12f + dx * 8.6f, 12f + dy * 8.6f)
      }
    }
    PiGlyph.Monitor -> {
      box(3f, 4.5f, 18f, 12f, 2.2f)
      line(12f, 16.5f, 12f, 20f)
      line(8.5f, 20f, 15.5f, 20f)
    }
    PiGlyph.Pin -> {
      path {
        moveTo(8.5f * u, 4f * u); lineTo(15.5f * u, 4f * u); lineTo(14.6f * u, 10f * u)
        lineTo(17.5f * u, 14f * u); lineTo(6.5f * u, 14f * u); lineTo(9.4f * u, 10f * u); close()
      }
      line(12f, 14f, 12f, 20f)
    }
    PiGlyph.Camera -> {
      path {
        moveTo(8.5f * u, 7f * u); lineTo(10f * u, 4.5f * u); lineTo(14f * u, 4.5f * u); lineTo(15.5f * u, 7f * u)
      }
      box(3f, 7f, 18f, 12.5f, 2.5f)
      ring(12f, 13f, 3.4f)
    }
    PiGlyph.Lock -> {
      box(5f, 10.5f, 14f, 10f, 2.5f)
      path {
        moveTo(8f * u, 10.5f * u); lineTo(8f * u, 7.5f * u)
        cubicTo(8f * u, 2.2f * u, 16f * u, 2.2f * u, 16f * u, 7.5f * u); lineTo(16f * u, 10.5f * u)
      }
      dot(12f, 15.5f)
    }
    PiGlyph.Chat -> {
      path {
        moveTo(4f * u, 5.5f * u); lineTo(20f * u, 5.5f * u); lineTo(20f * u, 16f * u)
        lineTo(9.5f * u, 16f * u); lineTo(4f * u, 20f * u); close()
      }
      line(8f, 9.2f, 16f, 9.2f)
      line(8f, 12.6f, 13.5f, 12.6f)
    }
    PiGlyph.External -> {
      path {
        moveTo(13f * u, 5f * u); lineTo(19f * u, 5f * u); lineTo(19f * u, 11f * u)
      }
      line(19f, 5f, 11f, 13f)
      path {
        moveTo(10f * u, 6f * u); lineTo(6f * u, 6f * u)
        quadraticTo(5f * u, 6f * u, 5f * u, 7f * u)
        lineTo(5f * u, 18f * u)
        quadraticTo(5f * u, 19f * u, 6f * u, 19f * u)
        lineTo(17f * u, 19f * u)
        quadraticTo(18f * u, 19f * u, 18f * u, 18f * u)
        lineTo(18f * u, 14f * u)
      }
    }
    PiGlyph.Cards -> {
      box(4f, 4f, 16f, 6.5f, 2f)
      box(4f, 13.5f, 16f, 6.5f, 2f)
    }
  }
}
