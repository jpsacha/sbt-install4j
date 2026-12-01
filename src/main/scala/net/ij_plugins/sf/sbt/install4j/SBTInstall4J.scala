/*
 * Copyright 2014-2026 Jarek Sacha (jpsacha -at- gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.ij_plugins.sf.sbt.install4j

import net.ij_plugins.sf.sbt.install4j.Defaults as My
import net.ij_plugins.sf.sbt.install4j.PluginCompat.*
import sbt.*
import sbt.Keys.*
import sbt.complete.DefaultParsers.*

import java.io.{File, IOException}
import scala.collection.mutable
import scala.sys.process.{Process, ProcessLogger}

/** SBT plugin for building installers with Install4J. */
object SBTInstall4J extends sbt.AutoPlugin {

  object autoImport {
    lazy val install4j: InputKey[Unit] = InputKey[Unit](
      "install4j",
      "Builds Install4J project. " +
        "It can take optional arguments that are passed to the Install4J compiler. " +
        "Refer to `install4jc` documentation in Install4J Help for list of supported command line options."
    )

    lazy val install4jCopyDependedJars: TaskKey[File] = TaskKey[File](
      "install4jCopyDependedJars",
      "Copies project dependencies to directory `install4jDependedJarsDir`."
    )

    lazy val install4jCopyDependedJarsExclusions: SettingKey[Seq[String]] = SettingKey[Seq[String]](
      "install4jCopyDependedJarsExclusions",
      "List of regex expressions that match files that will be excluded from copying."
    )

    lazy val install4jCopyDependedJarsEnabled: SettingKey[Boolean] = SettingKey[Boolean](
      "install4jCopyDependedJarsEnabled",
      "if `true` dependent jars will be copied, if `false` they will be not."
    )

    lazy val install4jHomeDir: SettingKey[File] = SettingKey[File](
      "install4jHomeDir",
      "Install4J installation directory. " +
        "Used for the default of `install4jcFile` and to locate files such as `resource/i4jruntime.jar`. " +
        s"Default can be set with environment variable ${My.INSTALL4J_HOME_ENV}."
    )

    lazy val install4jcFile: SettingKey[File] = SettingKey[File](
      "install4jcFile",
      "Location of the install4j's command line compiler `install4jc[.exe]`. " +
        "It can be found in the `bin` directory of the install4j installation. " +
        s"Default can be set with environment variable ${My.INSTALL4JC_FILE_ENV}." +
        ""
    )

    lazy val install4jProjectFile: SettingKey[String] = SettingKey[String](
      "install4jProjectFile",
      "Relative path to the install4j project file that should be built."
    )

    lazy val install4jDependedJarsDir: SettingKey[String] = SettingKey[String](
      "install4jDependedJarsDir",
      "Location where dependent jars will be copied. " +
        "Relative path is resolved against the project base directory. Default is `lib` in `crossTarget`."
    )

    lazy val install4jExtraOptions: SettingKey[Seq[String]] = SettingKey[Seq[String]](
      "install4jExtraOptions",
      "Additional command line options passed to the compiler."
    )

    lazy val install4jVerbose: SettingKey[Boolean] = SettingKey[Boolean](
      "install4jVerbose",
      "Enables verbose mode."
    )

    lazy val install4jRelease: SettingKey[String] = SettingKey[String](
      "install4jRelease",
      "Override the application version. " +
        "Version number components can be alphanumeric and should be separated by dots, dashes or underscores. "
    )

    lazy val install4jCompilerVariables: SettingKey[Map[String, String]] = SettingKey[Map[String, String]](
      "install4jCompilerVariables",
      "Override a compiler variable with a different value. " +
        "In the map, the `key` is variable's name, the `value` is variable's value."
    )
  }

  import net.ij_plugins.sf.sbt.install4j.SBTInstall4J.autoImport.*

  override def projectSettings: Seq[Def.Setting[?]] = Seq(
    install4j := {
      // get the result of parsing
      val extraArgs: Seq[String] = spaceDelimited("<arg>").parsed
      streams.value.log.debug(prefix + "extraArgs: "+ extraArgs.mkString(", "))

      // Run dependent tasks first
      val _v1 = (Compile / packageBin).value
      assert(_v1 != null)
      val _v2 = install4jCopyDependedJars.value
      assert(_v2 != null)

      val install4jCompiler = install4jcFile.value.getCanonicalFile
      val install4jProject  = new File(baseDirectory.value, install4jProjectFile.value).getCanonicalFile
      runInstall4J(
        install4jCompiler,
        install4jProject,
        verbose = install4jVerbose.value,
        release = install4jRelease.value,
        compilerVariables = install4jCompilerVariables.value,
        extraOptions = install4jExtraOptions.value,
        extraArgs = extraArgs,
        streams.value
      )
    },
    // Uncached: copies files, has to run every time (sbt 2 caches tasks by default)
    install4jCopyDependedJars := Def.uncached {
      implicit val conv: xsbti.FileConverter = fileConverter.value
      copyDependedJars(
        toFiles((Runtime / dependencyClasspath).value),
        resolveDir(baseDirectory.value, install4jDependedJarsDir.value),
        install4jCopyDependedJarsExclusions.value,
        install4jCopyDependedJarsEnabled.value,
        streams.value
      )
    },
    install4jCopyDependedJarsExclusions := Seq(
      // Source archives
      """\S*-src\.\S*""",
      """\S*-sources\.\S*""",
      """\S*_src_\S*""",
      // Javadoc
      """\S*-javadoc\.\S*""",
      """\S*_javadoc_\S*""",
      // Scaladoc
      """\S*-scaladoc\.\S*""",
      """\S*_scaladoc_\S*"""
    ),
    install4jCopyDependedJarsEnabled := true,
    install4jDependedJarsDir         := (crossTarget.value / "lib").getPath,
    install4jExtraOptions            := Seq.empty[String],
    install4jHomeDir                 := file(My.install4jHomeDir().getCanonicalPath),
    install4jcFile                   := file(My.install4jCompilerFile(install4jHomeDir.value).getCanonicalPath),
    install4jProjectFile             := "installer/installer.install4j",
    install4jVerbose                 := false,
    install4jRelease                 := "",
    install4jCompilerVariables       := Map.empty
  )

  private def prefix = "[sbt-install4j] "

  /** Resolve `path` against `baseDir`, unless it is already absolute. */
  private def resolveDir(baseDir: File, path: String): File = {
    val f = new File(path)
    if (f.isAbsolute) f else new File(baseDir, path)
  }

  private def copyDependedJars(
    libs: Seq[File],
    libDir: File,
    exclusions: Seq[String],
    enabled: Boolean,
    taskStreams: TaskStreams
  ): File = {
    val logger = taskStreams.log
    if (!enabled) {
      logger.debug(prefix + "Copying of dependent jars is disabled")
    } else {
      // Jars to copy, keyed by target name. If two jars have the same name, the last one wins.
      val jars = mutable.LinkedHashMap.empty[String, File]
      libs.foreach { file =>
        if (file.exists) {
          if (file.isDirectory) {
            logger.warn(prefix + "Dependent directories not supported. Consider using `exportJars := true`")
          } else if (exclusions.forall(!file.name.matches(_))) {
            if (file.name.toLowerCase.endsWith(".jar")) {
              jars.get(file.name).foreach { other =>
                logger.warn(prefix + s"Duplicate jar name, ${file.absolutePath} replaces ${other.absolutePath}")
              }
              jars(file.name) = file
            } else {
              logger.warn(prefix + "Skipping non *.jar: " + file.absolutePath)
            }
          }
        }
      }

      // Sync removes jars copied by a previous run that are no longer dependencies.
      // Files that were not copied by this task are left alone.
      val store = taskStreams.cacheStoreFactory.make("install4j-depended-jars")
      Sync.sync(store)(jars.values.map(f => f -> libDir / f.name).toList)
    }

    libDir
  }

  private def runInstall4J(
    compiler: File,
    project: File,
    verbose: Boolean,
    release: String,
    compilerVariables: Map[String, String],
    extraOptions: Seq[String],
    extraArgs: Seq[String],
    taskStreams: TaskStreams
  ): Unit = {
    val logger = taskStreams.log

    logger.debug(prefix + "compiler          : " + compiler.getAbsolutePath)
    if (!compiler.exists) throw new IOException(
      "Install4J Compiler not found at: " + compiler.getAbsolutePath + ". " +
        s"Set its location using environment variable ${My.INSTALL4JC_FILE_ENV} or setting `install4jcFile`."
    )

    logger.debug(prefix + "project           : " + project.getAbsolutePath)
    if (!project.exists) {
      throw new IOException("install4j project file not found: " +
        "" + project.getAbsolutePath)
    }

    logger.debug(prefix + "release          : " + release)
    logger.debug(prefix + "compilerVariables: " + compilerVariables.size)
    compilerVariables.foreach { case (k, v) =>
      logger.debug(prefix + s"  compilerVariable $k: $v")
    }
    logger.debug(prefix + "extraOptions     : " + extraOptions.size)
    extraOptions.foreach { v => logger.debug(prefix + s"  extraOption: $v") }
    logger.debug(prefix + "extraArgs        : " + extraArgs.size)
    extraArgs.foreach { v => logger.debug(prefix + s"  extraArgs: $v") }

    // Compiler variables are passed in a file, `-D` cannot pass values containing commas
    val variablesFile =
      if (compilerVariables.isEmpty) None
      else {
        val file = taskStreams.cacheDirectory / "install4j-variables.txt"
        IO.write(file, variablesFileContent(compilerVariables), IO.utf8)
        logger.debug(prefix + "variables file   : " + file.getAbsolutePath)
        Some(file)
      }

    val commandLine =
      buildCommandLine(compiler, project, verbose, release, variablesFile, extraOptions, extraArgs)

    logger.debug(prefix + "executing command: " + commandLine.mkString(" "))
    val exitCode = Process(commandLine).!(ProcessLogger(line => logger.info(line), line => logger.warn(line)))
    if (exitCode != 0) throw new IOException(s"install4j compiler failed with exit code $exitCode")
  }

  /**
   * Content of a file with compiler variables, passed to `install4jc` with `--var-file`.
   *
   * The format is one `NAME=VALUE` per line, without escaping; lines starting with `#` are comments.
   * Unlike `-D`, values can contain commas. Names and values are trimmed.
   *
   * @throws IllegalArgumentException if a name or a value cannot be represented in the file.
   */
  private[install4j] def variablesFileContent(compilerVariables: Map[String, String]): String = {
    def hasLineBreak(s: String) = s.exists(c => c == '\n' || c == '\r')
    compilerVariables.map { case (k, v) =>
      val name  = k.trim
      val value = v.trim
      require(
        name.nonEmpty && !name.contains('=') && !name.startsWith("#") && !hasLineBreak(name),
        prefix + s"Invalid compiler variable name: '$k'. " +
          "Name cannot be empty, contain '=' or line breaks, or start with '#'."
      )
      require(
        !hasLineBreak(value),
        prefix + s"Value of compiler variable '$name' cannot contain line breaks."
      )
      name + "=" + value + "\n"
    }.mkString
  }

  /** Assemble the `install4jc` command line. Each element is passed as a separate argument, no shell is involved. */
  private[install4j] def buildCommandLine(
    compiler: File,
    project: File,
    verbose: Boolean,
    release: String,
    variablesFile: Option[File],
    extraOptions: Seq[String],
    extraArgs: Seq[String]
  ): Seq[String] = {
    val commandLine = mutable.ListBuffer.empty[String]

    commandLine += compiler.getCanonicalPath

    // Verbose
    if (verbose) commandLine += "--verbose"

    // Release
    if (release.trim.nonEmpty) commandLine += "--release=" + release.trim

    // Compiler variables, the file is written in UTF-8
    variablesFile.foreach(f => commandLine += "--var-file=UTF-8:" + f.getAbsolutePath)

    commandLine += project.getPath

    commandLine ++= extraOptions

    commandLine ++= extraArgs

    commandLine.toList
  }
}
