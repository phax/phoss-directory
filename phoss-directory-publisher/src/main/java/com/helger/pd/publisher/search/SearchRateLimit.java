/*
 * Copyright (C) 2015-2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.pd.publisher.search;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.pd.indexer.settings.PDServerConfiguration;
import com.helger.peppol.api.ratelimit.IRateLimiter;
import com.helger.peppol.api.ratelimit.SlidingWindowRateLimiter;

import jakarta.annotation.Nullable;

public final class SearchRateLimit
{
  // Before the Instance, because it is used in the constructor
  private static final Logger LOGGER = LoggerFactory.getLogger (SearchRateLimit.class);
  public static final SearchRateLimit INSTANCE = new SearchRateLimit ();

  private final IRateLimiter m_aRequestRateLimiter;

  private SearchRateLimit ()
  {
    final long nRequestsPerSec = PDServerConfiguration.getRESTAPIMaxRequestsPerSecond ();
    if (nRequestsPerSec > 0)
    {
      // Limit per key
      m_aRequestRateLimiter = new SlidingWindowRateLimiter (Duration.ofSeconds (1), nRequestsPerSec);
      LOGGER.info ("Installed search rate limiter with a maximum of " + nRequestsPerSec + " requests per second");
    }
    else
    {
      m_aRequestRateLimiter = null;
      LOGGER.info ("Search API runs without limit");
    }
  }

  @Nullable
  public IRateLimiter rateLimiter ()
  {
    return m_aRequestRateLimiter;
  }
}
