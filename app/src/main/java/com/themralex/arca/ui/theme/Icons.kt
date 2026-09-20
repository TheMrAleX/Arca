package com.themralex.arca.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Iconos del diseño: trazo de 1,7-1,8 con extremos redondeados sobre una rejilla de 24.
 * Los `path` vienen tal cual de los SVG de `design/pantallas/`; círculos y rectángulos
 * se convierten a path con [c] y [r].
 */
object AppIcons {

    private fun c(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun r(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}" +
            "h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

    private fun stroke(name: String, width: Float, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) {
            b.addPath(
                pathData = PathParser().parsePathString(p).toNodes(),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    private fun fill(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) {
            b.addPath(pathData = PathParser().parsePathString(p).toNodes(), fill = SolidColor(Color.White))
        }
        return b.build()
    }

    /**
     * La marca: tres barras que menguan. Misma proporción que logos_svg/arca-icono.svg,
     * llevada a la rejilla de 24 de los demás iconos.
     */
    val Mark = fill(
        "mark",
        r(5.28f, 6f, 13.44f, 2.64f, 1.32f),
        r(5.28f, 10.68f, 9.6f, 2.64f, 1.32f),
        r(5.28f, 15.36f, 5.76f, 2.64f, 1.32f),
    )

    // --- navegación
    val Home = stroke("home", 1.8f, "M4 10.4L12 4l8 6.4V19a1 1 0 0 1-1 1h-4.5v-5.6h-5V20H5a1 1 0 0 1-1-1z")
    val Search = stroke("search", 1.8f, c(11f, 11f, 7f), "M20 20l-3.8-3.8")
    val Library = stroke(
        "library", 1.8f,
        r(3.5f, 4f, 7f, 7f, 1.6f), r(13.5f, 4f, 7f, 7f, 1.6f), r(3.5f, 13f, 7f, 7f, 1.6f), r(13.5f, 13f, 7f, 7f, 1.6f),
    )
    val Settings = stroke(
        "settings", 1.8f,
        "M4 7.5h8", "M18.5 7.5H20", "M4 16.5h4", "M14.5 16.5H20", c(15.2f, 7.5f, 2.4f), c(10.8f, 16.5f, 2.4f),
    )

    // --- flechas y acciones
    val ChevronRight = stroke("chevron_right", 2.2f, "M9.5 5l7 7-7 7")
    val ChevronDown = stroke("chevron_down", 2.4f, "M6 9.5l6 6 6-6")
    val Back = stroke("back", 2f, "M14.5 5l-7 7 7 7")
    val Up = stroke("up", 2f, "M7 10l5-5 5 5", "M12 5v14")
    val Close = stroke("close", 2.4f, "M6 6l12 12M18 6L6 18")
    val Plus = stroke("plus", 2f, "M12 5.5v13M5.5 12h13")
    val Minus = stroke("minus", 2.2f, "M5.5 12h13")
    val Check = stroke("check", 1.9f, "M5 12.5l4.5 4.5L19 7.5")
    val More = fill("more", c(12f, 5.5f, 1.7f), c(12f, 12f, 1.7f), c(12f, 18.5f, 1.7f))
    val Refresh = stroke("refresh", 1.9f, "M20.5 12a8.5 8.5 0 1 1-2.6-6.1", "M20.5 4v5h-5")
    val Sort = stroke("sort", 1.8f, "M7 4v16M7 20l-3.2-3.4M17 20V4M17 4l3.2 3.4")
    val Filter = stroke("filter", 1.8f, "M4 6.5h16", "M6.5 12h11", "M9.5 17.5h5")
    val Lines = stroke("lines", 1.8f, "M4 6h16", "M4 12h16", "M4 18h10")
    val Download = stroke("download", 1.8f, "M12 4v10", "M8 10.5l4 4 4-4", "M5 19h14")
    val Upload = stroke("upload", 1.8f, "M12 14V4", "M8 7.5l4-4 4 4", "M5 19h14")
    val Clock = stroke("clock", 1.8f, "M12 7.5V12l3 1.6", c(12f, 12f, 8.5f))
    val History = stroke("history", 1.8f, "M12 4.5v7.5l5 2.6", c(12f, 12f, 8.5f))

    // --- estado
    val Info = stroke("info", 1.7f, c(12f, 12f, 8.5f), "M12 11.5v5", "M12 8.2h.01")
    val Alert = stroke("alert", 2f, "M12 8v4.5", "M12 16.2h.01", c(12f, 12f, 8.5f))
    val Warning = stroke(
        "warning", 1.9f,
        "M12 8.5v4.5", "M12 16.5h.01", "M10.3 3.9L2.8 17.2A2 2 0 0 0 4.5 20.2h15a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z",
    )
    val Question = stroke("question", 1.9f, "M9.6 9.2a2.5 2.5 0 1 1 3.3 2.4c-.6.2-.9.8-.9 1.4v.6", "M12 17.2h.01")
    val Copy = stroke("copy", 1.8f, r(8f, 3.5f, 12.5f, 12.5f, 2.2f), "M16 20.5H5.5a2 2 0 0 1-2-2V8")
    val File = stroke("file", 1.7f, "M13.5 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8.5z", "M13.5 3v5.5H19")
    val Folder = stroke("folder", 1.8f, "M3 7.5a2 2 0 0 1 2-2h3.7l1.8 2.2H19a2 2 0 0 1 2 2v7.8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Lock = stroke("lock", 1.8f, r(4.5f, 10.5f, 15f, 9.5f, 2.6f), "M8 10.5V8a4 4 0 0 1 8 0v2.5")
    val Unlock = stroke("unlock", 1.8f, r(4.5f, 10.5f, 15f, 9.5f, 2.6f), "M8 10.5V8a4 4 0 0 1 7.6-1.7")
    val Monitor = stroke("monitor", 1.7f, "M8 20.5h8", "M12 17v3.5", r(2.5f, 3.5f, 19f, 13.5f, 2.4f))
    val NoResults = stroke("no_results", 1.6f, c(11f, 11f, 7f), "M20 20l-3.8-3.8", "M8.8 8.8l4.4 4.4", "M13.2 8.8l-4.4 4.4")
    val Eye = stroke("eye", 1.8f, "M2.5 12s3.5-6.5 9.5-6.5 9.5 6.5 9.5 6.5-3.5 6.5-9.5 6.5S2.5 12 2.5 12z", c(12f, 12f, 2.8f))
    val EyeOff = stroke("eye_off", 1.8f, "M4 4l16 16", "M10.2 5.7A9.6 9.6 0 0 1 12 5.5c6 0 9.5 6.5 9.5 6.5a17 17 0 0 1-2.6 3.4", "M6.6 7.2C4 9 2.5 12 2.5 12s3.5 6.5 9.5 6.5c1.4 0 2.7-.4 3.8-.9")
    val Trash = stroke("trash", 1.8f, "M4.5 7h15", "M9.5 7V5a1.5 1.5 0 0 1 1.5-1.5h2A1.5 1.5 0 0 1 14.5 5v2", "M6.5 7l.8 11.6a2 2 0 0 0 2 1.9h5.4a2 2 0 0 0 2-1.9L17.5 7")
    val Edit = stroke("edit", 1.8f, "M4 20h4L19 9a2.8 2.8 0 0 0-4-4L4 16z", "M13.5 6.5l4 4")
    val Image = stroke("image", 1.7f, r(3f, 4.5f, 18f, 15f, 2.6f), "M4 17l4.8-4.8 3.2 3.2 2.6-2.6L20 16.5", c(9f, 9.5f, 1.4f))
    val User = stroke("user", 1.8f, c(12f, 8f, 3.8f), "M4.8 20.2a7.6 7.6 0 0 1 14.4 0")
    val Database = stroke(
        "database", 1.7f,
        "M4 6.5c0-1.4 3.6-2.5 8-2.5s8 1.1 8 2.5-3.6 2.5-8 2.5-8-1.1-8-2.5z",
        "M4 6.5v11c0 1.4 3.6 2.5 8 2.5s8-1.1 8-2.5v-11", "M4 12c0 1.4 3.6 2.5 8 2.5s8-1.1 8-2.5",
    )

    // --- reproducción
    val Play = fill("play", "M8 5.5v13l11-6.5z")
    val PlaySmall = fill("play_small", "M9 5.5v13l10-6.5z")
    val Pause = fill("pause", r(6.5f, 4.5f, 4.4f, 15f, 1.6f), r(13.1f, 4.5f, 4.4f, 15f, 1.6f))
    val SkipNext = fill("skip_next", "M6 5.5v13l9-6.5z", r(16.4f, 5.5f, 2.6f, 13f, 1.2f))
    val Replay10 = stroke("replay10", 1.5f, "M12 5.2a6.8 6.8 0 1 1-6.6 8.3", "M12 5.2L14.8 2.6", "M12 5.2L14.8 7.8")
    val Forward10 = stroke("forward10", 1.5f, "M12 5.2a6.8 6.8 0 1 0 6.6 8.3", "M12 5.2L9.2 2.6", "M12 5.2L9.2 7.8")
    val Subtitles = stroke(
        "subtitles", 1.7f,
        r(3f, 5.5f, 18f, 13f, 3f), "M10 10.8a2.6 2.6 0 1 0 0 2.4", "M17.2 10.8a2.6 2.6 0 1 0 0 2.4",
    )
    val Audio = stroke("audio", 1.7f, "M4 9.2h3.2L11.5 5.5v13L7.2 14.8H4z", "M15 9.6a3.6 3.6 0 0 1 0 4.8", "M17.8 7.2a7 7 0 0 1 0 9.6")
    val AudioLow = stroke("audio_low", 1.7f, "M4 9.2h3.2L11.5 5.5v13L7.2 14.8H4z", "M15 9.6a3.6 3.6 0 0 1 0 4.8")
    val Mute = stroke("mute", 1.7f, "M4 9.2h3.2L11.5 5.5v13L7.2 14.8H4z", "M15.5 9.5l5 5", "M20.5 9.5l-5 5")
    val Fit = stroke(
        "fit", 1.8f,
        "M4 9V5.6a1.6 1.6 0 0 1 1.6-1.6H9", "M20 9V5.6A1.6 1.6 0 0 0 18.4 4H15",
        "M4 15v3.4A1.6 1.6 0 0 0 5.6 20H9", "M20 15v3.4a1.6 1.6 0 0 1-1.6 1.6H15",
    )
    val Cast = stroke(
        "cast", 1.7f,
        "M4 7.5V6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2h-4", "M3 13a6 6 0 0 1 6 6", "M3 17.5a2.5 2.5 0 0 1 2.5 2.5",
    )
    val Pip = stroke("pip", 1.7f, r(2.5f, 4.5f, 19f, 15f, 2.4f), r(12f, 12f, 7f, 5f, 1.2f))
    val Rotate = stroke("rotate", 1.8f, r(6.5f, 3f, 11f, 18f, 2.4f), "M10.5 18h3")
    val Brightness = stroke(
        "brightness", 1.8f,
        c(12f, 12f, 3.6f), "M12 3.5v1.8", "M12 18.7v1.8", "M3.5 12h1.8", "M18.7 12h1.8",
        "M6 6l1.3 1.3", "M16.7 16.7L18 18", "M6 18l1.3-1.3", "M16.7 7.3L18 6",
    )
    val Speed = stroke("speed", 1.8f, "M4.2 16.5a8.5 8.5 0 1 1 15.6 0", "M12 13l3.5-4")
}
