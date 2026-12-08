package eu.tintera.plume.gradle

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

// Ořez tvarem s různými rohy na desktopu. Viz „Ořez tvarem s různými rohy" v
// docs/poznatky/desktop.md.
//
// `GraphicsLayer.setOutline` (top-level funkce v `ui-graphics`) předává vrstvě zaoblený
// obdélník s různými rohy jako cestu z `Path.addRoundRect` (`Outline.Rounded.roundRectPath`).
// Skia takovou cestu pozná jako zaoblený obdélník a vrstva skiko v okně aplikace jí neořízne
// nic: co se kreslí uvnitř `Modifier.clip`, přeteče přes rohy do obdélníku — vlnka a zvýraznění
// pod myší u každého řádku na kraji bloku (seznam chatů, Nastavení). Přepis volá místo interního
// getteru `roundRectClipPath` z `:client:shared` (jvmMain), který vrátí tutéž cestu poskládanou
// z oblouků; tu vrstva ořezává správně. Stejné rohy jdou dál jako zaoblený obdélník bez cesty.
//
// Jen desktop. Android vrstvu ořezává sám a správně, iOS (taky skiko) přepsat nejde — klib
// Kotlin/Native se nepřepisuje.

private const val PATCHED_INTERNAL_NAME = "androidx/compose/ui/graphics/layer/GraphicsLayerKt"
private const val PATCHED_CLASS = "$PATCHED_INTERNAL_NAME.class"
private const val ROUNDED = "androidx/compose/ui/graphics/Outline\$Rounded"
private const val PATH_DESCRIPTOR = "()Landroidx/compose/ui/graphics/Path;"
private const val SET_OUTLINE_DESCRIPTOR =
    "(Landroidx/compose/ui/graphics/layer/GraphicsLayer;Landroidx/compose/ui/graphics/Outline;)V"

/** Funkce v `:client:shared`, kterou přepis volá: `RoundRectClipPath.kt`, `roundRectClipPath`. */
private const val HELPER_OWNER = "eu/tintera/plume/core/ui/RoundRectClipPathKt"
private const val HELPER_NAME = "roundRectClipPath"
private const val HELPER_DESCRIPTOR = "(L$ROUNDED;)Landroidx/compose/ui/graphics/Path;"

/**
 * V `setOutline(GraphicsLayer, Outline)` nahradí každé `Outline.Rounded.getRoundRectPath…()`
 * voláním [HELPER_NAME]. Zásobník je stejný (bere `Outline.Rounded`, vrací `Path?`), takže
 * rámce ani maximum zásobníku se nemění. Getter je interní a jeho jméno nese přípony modulu
 * (`getRoundRectPath$org_jetbrains_compose_ui_ui_graphics`), proto se hledá podle začátku.
 */
internal class RoundRectClipVisitor(next: ClassVisitor) : ClassVisitor(Opcodes.ASM9, next) {

    private var replaced = 0

    override fun visitMethod(
        access: Int,
        name: String?,
        descriptor: String?,
        signature: String?,
        exceptions: Array<out String>?,
    ): MethodVisitor {
        val next = super.visitMethod(access, name, descriptor, signature, exceptions)
        if (name != "setOutline" || descriptor != SET_OUTLINE_DESCRIPTOR) return next
        return object : MethodVisitor(Opcodes.ASM9, next) {
            override fun visitMethodInsn(opcode: Int, owner: String?, name: String?, descriptor: String?, isInterface: Boolean) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner == ROUNDED && name?.startsWith("getRoundRectPath") == true &&
                    descriptor == PATH_DESCRIPTOR
                ) {
                    replaced++
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER_OWNER, HELPER_NAME, HELPER_DESCRIPTOR, false)
                } else {
                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
                }
            }
        }
    }

    override fun visitEnd() {
        // Třída tu je, volání ne: Compose změnil `setOutline` (nebo chybu opravil). Bez pádu buildu
        // by se oprava tiše rozpojila.
        if (replaced == 0) {
            throw GradleException(
                "$PATCHED_INTERNAL_NAME.setOutline nevolá Outline.Rounded.getRoundRectPath — zkontroluj, " +
                    "jestli Compose nezměnil předávání obrysu vrstvě nebo chybu neopravil (ComposeClip.kt).",
            )
        }
        super.visitEnd()
    }
}

/**
 * Desktop: přepis jaru `ui-graphics-desktop` artifact transformem na `runtimeClasspath`. Ověří
 * se `javap -c` nad `ui-graphics-desktop-*-plume.jar` z classpath běžícího procesu: `setOutline`
 * volá `invokestatic eu/tintera/plume/core/ui/RoundRectClipPathKt.roundRectClipPath`.
 */
class ComposeClipDesktopPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.registerJarPatch("eu.tintera.plume.composeClipPatched", ComposeClipJarTransform::class.java)
    }
}

abstract class ComposeClipJarTransform : TransformAction<TransformParameters.None> {

    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val inputArtifact: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        patchJarClass(
            input = inputArtifact.get().asFile,
            outputs = outputs,
            jar = Regex("ui-graphics-desktop-\\d.*\\.jar"),
            classEntry = PATCHED_CLASS,
            missing = "zkontroluj, jestli Compose nepřesunul GraphicsLayer.setOutline (ComposeClip.kt).",
        ) { bytes -> rewriteClass(bytes, ::RoundRectClipVisitor) }
    }
}
