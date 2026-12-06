@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")
import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import java.io.File
fun main(args: Array<String>) {
 val disposable = Disposer.newDisposable()
 val env = KotlinCoreEnvironment.createForProduction(disposable, CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES)
 val factory = KtPsiFactory(env.project)
 var errors = 0; var count = 0
 File(args.firstOrNull() ?: "app/src").walkTopDown().filter { it.extension == "kt" }.forEach { f ->
  count++
  val psi = factory.createFile(f.name, f.readText())
  PsiTreeUtil.collectElementsOfType(psi, PsiErrorElement::class.java).forEach { e ->
   errors++; println("${f.path}:${f.readText().take(e.textOffset).count { it == '\n' }+1}: ${e.errorDescription}")
  }
 }
 Disposer.dispose(disposable)
 println("Kotlin syntax: $count files, $errors errors (not Android type checking)")
 check(errors == 0)
}
