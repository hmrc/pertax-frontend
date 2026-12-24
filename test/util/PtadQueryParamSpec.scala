/*
 * Copyright 2026 HM Revenue & Customs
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

package util

import play.api.test.FakeRequest
import testUtils.BaseSpec

class PtadQueryParamSpec extends BaseSpec {

  "PtadQueryParam" must {
    "be present when ptad=true" in {
      val request = FakeRequest("GET", "/personal-account?ptad=true")

      PtadQueryParam.value(request) mustBe Some("true")
      PtadQueryParam.isPresent(request) mustBe true
    }

    List("", "?ptad=false", "?ptad=", "?ptap=true").foreach { query =>
      s"not be present when the query string is '$query'" in {
        val request = FakeRequest("GET", s"/personal-account$query")

        PtadQueryParam.value(request) mustBe None
        PtadQueryParam.isPresent(request) mustBe false
      }
    }
  }
}
