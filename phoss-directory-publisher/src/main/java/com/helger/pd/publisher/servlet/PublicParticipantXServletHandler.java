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
package com.helger.pd.publisher.servlet;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.string.StringHelper;
import com.helger.http.CHttp;
import com.helger.http.CHttpHeader;
import com.helger.pd.indexer.mgr.PDMetaManager;
import com.helger.pd.publisher.app.AppCommonUI;
import com.helger.pd.publisher.app.pub.CMenuPublic;
import com.helger.pd.publisher.app.pub.PagePublicSearchSimple;
import com.helger.pd.publisher.search.SearchRateLimit;
import com.helger.peppolid.IParticipantIdentifier;
import com.helger.peppolid.factory.PeppolIdentifierFactory;
import com.helger.photon.core.requestparam.RequestParameterManager;
import com.helger.photon.uicore.css.CPageParam;
import com.helger.servlet.response.UnifiedResponse;
import com.helger.url.SimpleURL;
import com.helger.web.scope.IRequestWebScopeWithoutResponse;
import com.helger.xservlet.handler.simple.IXServletSimpleHandler;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The participant quick lookup servlet (issue #30). Handles only GET requests.
 *
 * @author Philip Helger
 */
public final class PublicParticipantXServletHandler implements IXServletSimpleHandler
{
  private static final Logger LOGGER = LoggerFactory.getLogger (PublicParticipantXServletHandler.class);

  public void handleRequest (@NonNull final IRequestWebScopeWithoutResponse aRequestScope,
                             @NonNull final UnifiedResponse aUnifiedResponse) throws Exception
  {
    if (SearchRateLimit.INSTANCE.rateLimiter () != null)
    {
      final String sRateLimitKey = "ip:" + aRequestScope.getRemoteAddr ();
      final boolean bOverLimit = SearchRateLimit.INSTANCE.rateLimiter ().isOverLimitWhenIncremented (sRateLimitKey);
      if (bOverLimit)
      {
        // Too Many Requests
        if (LOGGER.isDebugEnabled ())
          LOGGER.debug ("Rate limit exceeded for " + sRateLimitKey);

        aUnifiedResponse.setStatus (CHttp.HTTP_TOO_MANY_REQUESTS)
                        .addCustomResponseHeader (CHttpHeader.RETRY_AFTER, "2");
        return;
      }
    }

    // http://127.0.0.1:8080/participant -> null
    // http://127.0.0.1:8080/participant/ -> "/"
    // http://127.0.0.1:8080/participant/x -> "/x"
    final String sPathInfo = StringHelper.getNotNull (aRequestScope.getPathInfo (), "");
    final List <String> aParts = StringHelper.getExploded ('/', sPathInfo.substring (1));

    IParticipantIdentifier aPI = null;
    if (!aParts.isEmpty ())
    {
      final String sID = aParts.get (0);
      aPI = PDMetaManager.getIdentifierFactory ().parseParticipantIdentifier (sID);
      if (aPI == null)
      {
        // Maybe the scheme is missing
        // Check if there is a second part as in
        // /participant/iso6523-actorid-upis/9915:test
        if (aParts.size () >= 2)
        {
          final String sScheme = sID;
          final String sValue = aParts.get (1);
          aPI = PDMetaManager.getIdentifierFactory ().createParticipantIdentifier (sScheme, sValue);
        }
      }

      if (aPI == null)
      {
        // Still failure - try Peppol default scheme
        aPI = PDMetaManager.getIdentifierFactory ()
                           .createParticipantIdentifier (PeppolIdentifierFactory.INSTANCE.getDefaultParticipantIdentifierScheme (),
                                                         sID);
      }
    }

    if (aPI == null)
    {
      LOGGER.error ("Failed to resolve path '" + sPathInfo + "' to a participant ID!");
      aUnifiedResponse.setStatus (HttpServletResponse.SC_NOT_FOUND);
      return;
    }

    // Redirect to search result page
    final SimpleURL aTarget = RequestParameterManager.getInstance ()
                                                     .getLinkToMenuItem (aRequestScope,
                                                                         AppCommonUI.DEFAULT_LOCALE,
                                                                         CMenuPublic.MENU_SEARCH_SIMPLE)
                                                     .add (CPageParam.PARAM_ACTION, CPageParam.ACTION_VIEW)
                                                     .add (PagePublicSearchSimple.FIELD_QUERY, aPI.getURIEncoded ())
                                                     .add (PagePublicSearchSimple.FIELD_PARTICIPANT_ID,
                                                           aPI.getURIEncoded ());
    aUnifiedResponse.setRedirect (aTarget);
  }
}
