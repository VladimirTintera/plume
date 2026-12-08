package eu.tintera.plume.gradle

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.attributes.Attribute
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter

// Společný základ přepisů jarů Compose na desktopu (ComposeTextField.kt, ComposeClip.kt):
// artifact transform nad `runtimeClasspath` vstupního bodu, který v jednom jaru přepíše jednu
// třídu a ostatní jary nechá, jak jsou.

/**
 * Zaregistruje [transform] nad jary `runtimeClasspath` pod vlastním atributem [attributeName].
 * Každý přepis má atribut svůj, takže se dva přepisy na téže konfiguraci řetězí.
 */
internal fun Project.registerJarPatch(
    attributeName: String,
    transform: Class<out TransformAction<TransformParameters.None>>,
) {
    val patched = Attribute.of(attributeName, Boolean::class.javaObjectType)
    dependencies.apply {
        attributesSchema { attribute(patched) }
        artifactTypes.getByName("jar") { attributes.attribute(patched, false) }
        registerTransform(transform) {
            from.attribute(patched, false).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar")
            to.attribute(patched, true).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar")
        }
    }
    pluginManager.withPlugin("java") {
        configurations.named("runtimeClasspath") { attributes.attribute(patched, true) }
    }
}

/**
 * Jar [input], jehož jméno odpovídá [jar], zapíše s třídou [classEntry] přepsanou [patch];
 * ostatní jary pustí dál beze změny. Když v něm třída není, build spadne s [missing] — bump
 * Compose by jinak opravu tiše rozpojil.
 */
internal fun patchJarClass(
    input: File,
    outputs: TransformOutputs,
    jar: Regex,
    classEntry: String,
    missing: String,
    patch: (ByteArray) -> ByteArray,
) {
    if (!input.name.matches(jar)) {
        outputs.file(input)
        return
    }
    val output = outputs.file(input.nameWithoutExtension + "-plume.jar")
    var done = false
    ZipFile(input).use { zip ->
        ZipOutputStream(output.outputStream().buffered()).use { out ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                var bytes = zip.getInputStream(entry).use { it.readBytes() }
                if (entry.name == classEntry) {
                    bytes = patch(bytes)
                    done = true
                }
                out.putNextEntry(ZipEntry(entry.name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }
    if (!done) throw GradleException("${input.name} nemá $classEntry — $missing")
}

/**
 * Přepíše třídu [bytes] visitorem z [visitor]. Writer z readeru a bez COMPUTE_*: COMPUTE_FRAMES
 * by pro ostatní metody potřeboval načítat cizí třídy. Reader bez EXPAND_FRAMES, takže visitor,
 * který vkládá rámec, ho vkládá komprimovaný.
 */
internal fun rewriteClass(bytes: ByteArray, visitor: (ClassVisitor) -> ClassVisitor): ByteArray {
    val reader = ClassReader(bytes)
    val writer = ClassWriter(reader, 0)
    reader.accept(visitor(writer), 0)
    return writer.toByteArray()
}
