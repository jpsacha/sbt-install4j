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

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers.*

import java.io.File

class SBTInstall4JTest extends AnyFlatSpec {

  private val compiler = new File("install4jc")
  private val project  = new File("installer/example.install4j")
  private val varFile  = new File("vars.txt")

  private def commandLine(variablesFile: Option[File]): Seq[String] =
    SBTInstall4J.buildCommandLine(
      compiler,
      project,
      verbose = false,
      release = "",
      variablesFile = variablesFile,
      extraOptions = Seq.empty,
      extraArgs = Seq.empty
    )

  it should "pass the variables file with --var-file in UTF-8" in {
    commandLine(Some(varFile)) should contain("--var-file=UTF-8:" + varFile.getAbsolutePath)
  }

  it should "not pass -D or --var-file when there is no variables file" in {
    val cl = commandLine(None)
    cl should not contain "-D"
    cl.exists(_.startsWith("--var-file")) should be(false)
  }

  it should "place the project file after the options" in {
    val cl = commandLine(Some(varFile))

    cl.head should be(compiler.getCanonicalPath)
    cl.last should be(project.getPath)
  }

  "variablesFileContent" should "write one NAME=VALUE line per variable" in {
    SBTInstall4J.variablesFileContent(Map("sys.version" -> "1.2.3", "foo" -> "bar")) should be(
      "sys.version=1.2.3\nfoo=bar\n"
    )
  }

  it should "keep commas, spaces, '=', backslashes, and non-ASCII characters in values" in {
    SBTInstall4J.variablesFileContent(Map("a" -> "Foo, Inc. k=v C:\\dir café")) should be(
      "a=Foo, Inc. k=v C:\\dir café\n"
    )
  }

  it should "trim names and values" in {
    SBTInstall4J.variablesFileContent(Map(" a " -> " b ")) should be("a=b\n")
  }

  it should "be empty for no variables" in {
    SBTInstall4J.variablesFileContent(Map.empty) should be("")
  }

  it should "reject values with line breaks" in {
    an[IllegalArgumentException] should be thrownBy SBTInstall4J.variablesFileContent(Map("a" -> "b\nc"))
    an[IllegalArgumentException] should be thrownBy SBTInstall4J.variablesFileContent(Map("a" -> "b\rc"))
  }

  it should "reject invalid names" in {
    for (name <- Seq("", " ", "a=b", "#a", "a\nb"))
      an[IllegalArgumentException] should be thrownBy SBTInstall4J.variablesFileContent(Map(name -> "v"))
  }
}
