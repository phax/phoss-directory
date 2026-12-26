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
package com.helger.pd.publisher.aws;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.BeforeClass;
import org.junit.Test;

import com.helger.pd.publisher.PDPublisherTestRule;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.transfer.s3.S3TransferManager;

/**
 * Test class for class {@link S3Helper}.
 */
public final class S3HelperTest
{
  // Size of the full Business Card XML export in December 2026
  private static final long OBJECT_SIZE = 22_241_976_568L;
  // Simulated speed for a single part (32 MB/s). This must be slow enough that the last parts wait
  // longer than 10 seconds for a free connection, even with the bigger part size. Otherwise the test
  // also succeeds with the default timeout.
  private static final long BYTES_PER_MILLI = 32L * 1024 * 1024 / 1000;

  @BeforeClass
  public static void beforeClass ()
  {
    // S3Helper is initialized only once per JVM. Without this, all tests running afterwards would use
    // AWS instead of LocalStack
    PDPublisherTestRule.setLocalStackAWSProps ();
  }

  private static void _send (final HttpExchange aExchange, final String sXML) throws IOException
  {
    final byte [] aBytes = sXML.getBytes (StandardCharsets.UTF_8);
    aExchange.getResponseHeaders ().add ("Content-Type", "application/xml");
    aExchange.sendResponseHeaders (200, aBytes.length);
    aExchange.getResponseBody ().write (aBytes);
  }

  private static void _handle (final HttpExchange aExchange, final AtomicInteger aPartCount) throws IOException
  {
    try (aExchange)
    {
      aExchange.getRequestBody ().readAllBytes ();
      final String sQuery = String.valueOf (aExchange.getRequestURI ().getQuery ());
      switch (aExchange.getRequestMethod ())
      {
        case "HEAD":
          aExchange.getResponseHeaders ().add ("Content-Length", Long.toString (OBJECT_SIZE));
          aExchange.getResponseHeaders ().add ("ETag", "\"source\"");
          aExchange.sendResponseHeaders (200, -1);
          break;
        case "PUT":
          // UploadPartCopy
          final String [] aRange = aExchange.getRequestHeaders ()
                                            .getFirst ("x-amz-copy-source-range")
                                            .substring ("bytes=".length ())
                                            .split ("-");
          aPartCount.incrementAndGet ();
          Thread.sleep ((Long.parseLong (aRange[1]) - Long.parseLong (aRange[0]) + 1) / BYTES_PER_MILLI);
          _send (aExchange, "<CopyPartResult><ETag>\"part\"</ETag></CopyPartResult>");
          break;
        case "POST":
          if (sQuery.contains ("uploadId"))
            _send (aExchange,
                   "<CompleteMultipartUploadResult><ETag>\"done\"</ETag></CompleteMultipartUploadResult>");
          else
            _send (aExchange,
                   "<InitiateMultipartUploadResult><UploadId>id</UploadId></InitiateMultipartUploadResult>");
          break;
        default:
          aExchange.sendResponseHeaders (204, -1);
      }
    }
    catch (final InterruptedException ex)
    {
      Thread.currentThread ().interrupt ();
    }
  }

  /**
   * Copying a large object used to fail, because the parts waiting for a free HTTP connection ran into
   * the default timeout of 10 seconds.
   *
   * @throws Exception
   *         in case of error
   */
  @Test
  public void testCopyLargeObject () throws Exception
  {
    final AtomicInteger aPartCount = new AtomicInteger ();
    final HttpServer aServer = HttpServer.create (new InetSocketAddress (InetAddress.getLoopbackAddress (), 0), 0);
    final ExecutorService aExecutor = Executors.newVirtualThreadPerTaskExecutor ();
    aServer.setExecutor (aExecutor);
    aServer.createContext ("/", x -> _handle (x, aPartCount));
    aServer.start ();
    try (final S3AsyncClient aClient = S3Helper.configureForLargeObjects (S3AsyncClient.builder ())
                                               .region (Region.EU_WEST_1)
                                               .credentialsProvider (StaticCredentialsProvider.create (AwsBasicCredentials.create ("test",
                                                                                                                                   "test")))
                                               .forcePathStyle (Boolean.TRUE)
                                               .endpointOverride (URI.create ("http://localhost:" +
                                                                              aServer.getAddress ().getPort ()))
                                               .build ();
         final S3TransferManager aTransferMgr = S3TransferManager.builder ().s3Client (aClient).build ())
    {
      final var aResponse = aTransferMgr.copy (x -> x.copyObjectRequest (y -> y.sourceBucket ("bucket")
                                                                               .sourceKey ("export.xml.temp")
                                                                               .destinationBucket ("bucket")
                                                                               .destinationKey ("export.xml")))
                                        .completionFuture ()
                                        .join ()
                                        .response ();
      assertEquals ("\"done\"", aResponse.copyObjectResult ().eTag ());
      assertTrue ("Got " + aPartCount.get () + " parts", aPartCount.get () < 500);
    }
    finally
    {
      aServer.stop (0);
      aExecutor.shutdownNow ();
    }
  }
}
