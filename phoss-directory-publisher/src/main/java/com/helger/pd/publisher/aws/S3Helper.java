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

import java.io.File;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.state.ESuccess;
import com.helger.base.string.StringHelper;
import com.helger.base.system.SystemProperties;
import com.helger.mime.IMimeType;
import com.helger.pd.indexer.settings.PDServerConfiguration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudfront.CloudFrontUtilities;
import software.amazon.awssdk.services.cloudfront.model.CustomSignerRequest;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3AsyncClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.transfer.s3.S3TransferManager;
import software.amazon.awssdk.transfer.s3.model.CompletedCopy;
import software.amazon.awssdk.transfer.s3.model.CompletedFileUpload;
import software.amazon.awssdk.transfer.s3.model.Copy;
import software.amazon.awssdk.transfer.s3.model.FileUpload;
import software.amazon.awssdk.transfer.s3.progress.LoggingTransferListener;

public final class S3Helper
{
  private static final Logger LOGGER = LoggerFactory.getLogger (S3Helper.class);

  // When copying a large object, the SDK requests all parts at once, but only as many are processed in
  // parallel as there are HTTP connections (50 by default). All other parts wait for a free
  // connection. The SDK default of 10 seconds is too short for that, and as this timeout is not
  // retried, a single part timing out fails the whole copy.
  private static final Duration CONNECTION_ACQUISITION_TIMEOUT = Duration.ofMinutes (5);

  // The SDK default is 8 MB, which means more than 2,600 parts for a 22 GB export
  private static final long MULTIPART_PART_SIZE_BYTES = 64L * 1024 * 1024;

  // We run everything in EU West 1 (=Ireland)
  // Should be provided via EnvVar

  public static final S3Client S3_SYNC;
  public static final S3AsyncClient S3_ASYNC;
  public static final String S3_PUBLIC_URL;

  static
  {
    final String sBucketName = PDServerConfiguration.getS3BucketName ();

    final S3ClientBuilder aS3Builder;
    S3AsyncClientBuilder aS3AsyncBuilder;

    if ("true".equals (SystemProperties.getPropertyValue ("pd.aws.localstack")))
    {
      LOGGER.info ("Configuring S3 for LocalStack mode");
      final URI aEndpointOverride = URI.create ("http://localhost:4566");
      aS3Builder = S3Client.builder ()
                           .region (Region.US_EAST_1)
                           .credentialsProvider (StaticCredentialsProvider.create (AwsBasicCredentials.create ("test",
                                                                                                               "test")))
                           .endpointOverride (aEndpointOverride);
      aS3AsyncBuilder = S3AsyncClient.builder ()
                                     .region (Region.US_EAST_1)
                                     .credentialsProvider (StaticCredentialsProvider.create (AwsBasicCredentials.create ("test",
                                                                                                                         "test")))
                                     .endpointOverride (aEndpointOverride);
      // Constant URL for local stuff
      S3_PUBLIC_URL = "http://" + sBucketName + ".s3-website.localhost.localstack.cloud:4566/";
    }
    else
    {
      LOGGER.info ("Configuring S3 for AWS mode");
      aS3Builder = S3Client.builder ().region (Region.EU_WEST_1);
      aS3AsyncBuilder = S3AsyncClient.builder ().region (Region.EU_WEST_1);
      // Constant URL for local stuff
      S3_PUBLIC_URL = PDServerConfiguration.getS3WebsiteURLWithTrailingSlash ();
    }

    S3_SYNC = aS3Builder.serviceConfiguration (S3Configuration.builder ()
                                                              .pathStyleAccessEnabled (Boolean.TRUE)
                                                              .build ()).build ();
    S3_ASYNC = configureForLargeObjects (aS3AsyncBuilder).serviceConfiguration (S3Configuration.builder ()
                                                                                               .pathStyleAccessEnabled (Boolean.TRUE)
                                                                                               .build ()).build ();
  }

  /**
   * Configure the async S3 client so that it can upload and copy multi-gigabyte objects reliably.
   *
   * @param aBuilder
   *        The builder to modify. May not be <code>null</code>.
   * @return The same builder as provided. Never <code>null</code>.
   */
  @NonNull
  static S3AsyncClientBuilder configureForLargeObjects (@NonNull final S3AsyncClientBuilder aBuilder)
  {
    return aBuilder.multipartEnabled (Boolean.TRUE)
                   .multipartConfiguration (x -> x.minimumPartSizeInBytes (Long.valueOf (MULTIPART_PART_SIZE_BYTES)))
                   .httpClientBuilder (NettyNioAsyncHttpClient.builder ()
                                                              .connectionAcquisitionTimeout (CONNECTION_ACQUISITION_TIMEOUT));
  }

  /**
   * Build the publicly usable URL for an exported object. If
   * {@link PDServerConfiguration#isS3SigningEnabled()} is enabled, a CloudFront signed URL with a
   * limited validity is returned, so that the object can only be retrieved through a redirect
   * issued by this application. Otherwise the plain public URL is returned, as before.
   *
   * @param sKey
   *        The S3 key of the exported object. May neither be <code>null</code> nor empty.
   * @return The URL to redirect the caller to. Never <code>null</code>.
   * @since 0.18.0
   */
  @NonNull
  @Nonempty
  public static String getPublicURL (@NonNull @Nonempty final String sKey)
  {
    final String sPlainURL = S3_PUBLIC_URL + sKey;
    if (!PDServerConfiguration.isS3SigningEnabled ())
      return sPlainURL;

    final String sKeyPairID = PDServerConfiguration.getS3SigningKeyPairID ();
    final String sPrivateKey = PDServerConfiguration.getS3SigningPrivateKey ();
    if (StringHelper.isEmpty (sKeyPairID) || StringHelper.isEmpty (sPrivateKey))
      throw new IllegalStateException ("Export URL signing is enabled but " +
                                       PDServerConfiguration.KEY_S3_SIGNING_KEYPAIR_ID +
                                       " and/or " +
                                       PDServerConfiguration.KEY_S3_SIGNING_PRIVATE_KEY +
                                       " is not configured!");

    try
    {
      final Instant aExpiry = Instant.now ().plus (PDServerConfiguration.getS3SigningValidity ());
      final CustomSignerRequest aRequest = CustomSignerRequest.builder ()
                                                              .resourceUrl (sPlainURL + "*")
                                                              .privateKey (_parsePrivateKey (sPrivateKey))
                                                              .keyPairId (sKeyPairID)
                                                              .expirationDate (aExpiry)
                                                              .build ();
      final String sSignedURL = CloudFrontUtilities.create ().getSignedUrlWithCustomPolicy (aRequest).url ();

      final int nQueryStart = sSignedURL.indexOf ('?');
      if (nQueryStart < 0)
        throw new IllegalStateException ("The signed URL for key '" + sKey + "' contains no query string");
      return sPlainURL + sSignedURL.substring (nQueryStart);
    }
    catch (final RuntimeException ex)
    {
      throw new IllegalStateException ("Failed to sign the export URL for key '" + sKey + "'", ex);
    }
  }

  @NonNull
  private static PrivateKey _parsePrivateKey (@NonNull @Nonempty final String sPem)
  {
    try
    {
      final String sBase64 = sPem.replace ("-----BEGIN PRIVATE KEY-----", "")
                                 .replace ("-----END PRIVATE KEY-----", "")
                                 .replaceAll ("\\s", "");
      final byte [] aDER = Base64.getDecoder ().decode (sBase64);
      return KeyFactory.getInstance ("RSA").generatePrivate (new PKCS8EncodedKeySpec (aDER));
    }
    catch (final GeneralSecurityException | IllegalArgumentException ex)
    {
      throw new IllegalStateException ("The configured " +
                                       PDServerConfiguration.KEY_S3_SIGNING_PRIVATE_KEY +
                                       " is not a valid PEM encoded PKCS#8 RSA private key",
                                       ex);
    }
  }

  /**
   * Read the metadata of an S3 object without transferring its content.
   *
   * @param sBucketName
   *        Bucket name. May neither be <code>null</code> nor empty.
   * @param sKey
   *        Object key. May neither be <code>null</code> nor empty.
   * @return <code>null</code> if the object does not exist or cannot be read.
   * @since 0.18.1
   */
  @Nullable
  public static HeadObjectResponse headS3Object (@NonNull @Nonempty final String sBucketName,
                                                 @NonNull @Nonempty final String sKey)
  {
    try
    {
      return S3_SYNC.headObject (x -> x.bucket (sBucketName).key (sKey));
    }
    catch (final RuntimeException ex)
    {
      LOGGER.warn ("Failed to read metadata of S3 '" + sBucketName + "' / '" + sKey + "': " + ex.getMessage ());
      return null;
    }
  }

  @Nullable
  public static ResponseInputStream <GetObjectResponse> getS3Object (@NonNull @Nonempty final String sBucketName,
                                                                     @NonNull @Nonempty final String sKey)
  {
    try
    {
      LOGGER.info ("Reading from S3 '" + sBucketName + "' / '" + sKey + "'");

      return S3_SYNC.getObject (GetObjectRequest.builder ().bucket (sBucketName).key (sKey).build ());
    }
    catch (final RuntimeException ex)
    {
      throw new IllegalStateException ("Failed to read content of S3 '" + sBucketName + "' / '" + sKey + "'", ex);
    }
  }

  public static void putS3Object (@NonNull @Nonempty final String sBucketName,
                                  @NonNull @Nonempty final String sKey,
                                  @NonNull final File aFileToUpload,
                                  @NonNull final IMimeType aMimeType,
                                  @NonNull final String sContentDisposition)
  {
    LOGGER.info ("Writing to S3 '" + sBucketName + "' / '" + sKey + "' as '" + aMimeType.getAsString () + "'");

    try
    {
      final S3TransferManager aTransferMgr = S3TransferManager.builder ().s3Client (S3_ASYNC).build ();

      // main upload; TransferManager picks strategy based on size
      // Hmm: the checksum256 is not stored in LocalStack
      final PutObjectRequest aPutReq = PutObjectRequest.builder ()
                                                       .bucket (sBucketName)
                                                       .key (sKey)
                                                       .contentType (aMimeType.getAsString ())
                                                       .contentDisposition (sContentDisposition)
                                                       // Cache for 6h
                                                       .cacheControl ("max-age=21600, public")
                                                       .build ();

      final FileUpload aUpload = aTransferMgr.uploadFile (x -> x.putObjectRequest (aPutReq)
                                                                .source (aFileToUpload)
                                                                .addTransferListener (LoggingTransferListener.create ()));

      // wait for completion
      final CompletedFileUpload aCompletedUpload = aUpload.completionFuture ().join ();
      if (!aCompletedUpload.response ().sdkHttpResponse ().isSuccessful ())
        throw new IllegalStateException ("Failed to put S3 object '" + sBucketName + "' / '" + sKey + "'");

      if (LOGGER.isDebugEnabled ())
        LOGGER.debug ("Successfully wrote to S3 '" + sBucketName + "' / '" + sKey + "'");
    }
    catch (final IllegalStateException ex)
    {
      throw ex;
    }
    catch (final RuntimeException ex)
    {
      throw new IllegalStateException ("Failed to write to S3 '" + sBucketName + "' / '" + sKey + "'", ex);
    }
  }

  @NonNull
  public static ESuccess deleteS3Object (@NonNull @Nonempty final String sBucketName,
                                         @NonNull @Nonempty final String sKey)
  {
    LOGGER.info ("Deleting from S3 '" + sBucketName + "' / '" + sKey + "'");

    try
    {
      final DeleteObjectResponse aResponse = S3_SYNC.deleteObject (DeleteObjectRequest.builder ()
                                                                                      .bucket (sBucketName)
                                                                                      .key (sKey)
                                                                                      .build ());
      if (!aResponse.sdkHttpResponse ().isSuccessful ())
        return ESuccess.FAILURE;

      if (LOGGER.isDebugEnabled ())
        LOGGER.debug ("Successfully deleted from S3 '" + sBucketName + "' / '" + sKey + "'");
      return ESuccess.SUCCESS;
    }
    catch (final RuntimeException ex)
    {
      throw new IllegalStateException ("Failed to delete from S3 '" + sBucketName + "' / '" + sKey + "'", ex);
    }
  }

  @NonNull
  public static ESuccess copyS3Object (@NonNull @Nonempty final String sBucketName,
                                       @NonNull @Nonempty final String sOldKey,
                                       @NonNull @Nonempty final String sNewKey,
                                       @NonNull final IMimeType aMimeType,
                                       @NonNull final String sContentDisposition)
  {
    LOGGER.info ("Copying on S3 '" + sBucketName + "' / '" + sOldKey + "' to '" + sNewKey + "'");

    final S3TransferManager aTransferMgr = S3TransferManager.builder ().s3Client (S3_ASYNC).build ();

    // multipart copy; TransferManager picks strategy based on size
    final CopyObjectRequest aCopyReq = CopyObjectRequest.builder ()
                                                        .sourceBucket (sBucketName)
                                                        .sourceKey (sOldKey)
                                                        .destinationBucket (sBucketName)
                                                        .destinationKey (sNewKey)
                                                        .metadataDirective (MetadataDirective.REPLACE)
                                                        .contentType (aMimeType.getAsString ())
                                                        .contentDisposition (sContentDisposition)
                                                        .build ();

    final Copy aCopy = aTransferMgr.copy (x -> x.copyObjectRequest (aCopyReq)
                                                .addTransferListener (LoggingTransferListener.create ()));
    // wait for completion
    final CompletedCopy aCompletedCopy = aCopy.completionFuture ().join ();
    if (!aCompletedCopy.response ().sdkHttpResponse ().isSuccessful ())
      return ESuccess.FAILURE;

    if (false)
    {
      final HeadObjectResponse aHead = S3_SYNC.headObject (x -> x.bucket (sBucketName).key (sNewKey));
      LOGGER.info ("HeadResponse: " + aHead);
    }

    if (LOGGER.isDebugEnabled ())
      LOGGER.debug ("Successfully copied S3 '" + sBucketName + "' / '" + sOldKey + "' to '" + sNewKey + "'");
    return ESuccess.SUCCESS;
  }
}
