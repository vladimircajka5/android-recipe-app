# Recipe photo storage

Recipe gallery images and preparation step images are stored in Supabase Storage.
Room and Firestore retain their existing media models and store the public HTTPS
URLs. Recipe videos continue to use URLs. Comment photo storage is unchanged.

## Local configuration

Add the following properties to the root `local.properties` file, preserving the
existing Android SDK configuration:

```properties
supabase.url=https://<project-ref>.supabase.co
supabase.publishableKey=<project-publishable-key>
```

Use the team's existing Supabase project and perform a Gradle sync.
`app/build.gradle.kts` exposes these properties through `BuildConfig.SUPABASE_URL`
and `BuildConfig.SUPABASE_PUBLISHABLE_KEY`.

Do not commit `local.properties`, database passwords, service-role keys or other
privileged credentials. The Android client only needs the publishable key and
the existing Firebase user session.

## Supabase bucket

In the existing Supabase project, create a Storage bucket with these settings:

| Setting | Value |
| --- | --- |
| Name | `recipe-photos` |
| Public | Yes |
| Maximum file size | 15 MB |
| Allowed MIME types | `image/*` |

The client additionally checks that the selected file is a decodable image and
is no larger than 15,000,000 bytes.

Object paths:

```text
recipe-photos/<firebase-user-id>/<recipe-id>/gallery/<photo-uuid>
recipe-photos/<firebase-user-id>/<recipe-id>/steps/<photo-uuid>
```

The first gallery image is the recipe cover. Each preparation step retains its
own ordered photo references. The public bucket supports the existing Glide
image loading and HTTPS photo references used by other modules.

## Storage access policies

The existing Firebase third-party authentication integration must be enabled.
The following SQL defines the three recipe-photo policies for the team's
Firebase project. Run it in the Supabase SQL Editor when provisioning the bucket
or restoring its configuration. It replaces only the named recipe-photo
policies; it does not modify the comment-photo policies.

```sql
BEGIN;

DROP POLICY IF EXISTS "Verified users can upload their own recipe photos"
ON storage.objects;
DROP POLICY IF EXISTS "Verified users can select their own recipe photos"
ON storage.objects;
DROP POLICY IF EXISTS "Verified users can delete their own recipe photos"
ON storage.objects;

CREATE POLICY "Verified users can upload their own recipe photos"
ON storage.objects
FOR INSERT
TO anon, authenticated
WITH CHECK (
    bucket_id = 'recipe-photos'
    AND (SELECT auth.jwt() ->> 'iss') = 'https://securetoken.google.com/android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'aud') = 'android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'email_verified') = 'true'
    AND NULLIF((SELECT auth.jwt() ->> 'sub'), '') IS NOT NULL
    AND (storage.foldername(name))[1] = (SELECT auth.jwt() ->> 'sub')
);

CREATE POLICY "Verified users can select their own recipe photos"
ON storage.objects
FOR SELECT
TO anon, authenticated
USING (
    bucket_id = 'recipe-photos'
    AND (SELECT auth.jwt() ->> 'iss') = 'https://securetoken.google.com/android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'aud') = 'android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'email_verified') = 'true'
    AND NULLIF((SELECT auth.jwt() ->> 'sub'), '') IS NOT NULL
    AND (storage.foldername(name))[1] = (SELECT auth.jwt() ->> 'sub')
);

CREATE POLICY "Verified users can delete their own recipe photos"
ON storage.objects
FOR DELETE
TO anon, authenticated
USING (
    bucket_id = 'recipe-photos'
    AND (SELECT auth.jwt() ->> 'iss') = 'https://securetoken.google.com/android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'aud') = 'android-recipe-app-3eada'
    AND (SELECT auth.jwt() ->> 'email_verified') = 'true'
    AND NULLIF((SELECT auth.jwt() ->> 'sub'), '') IS NOT NULL
    AND (storage.foldername(name))[1] = (SELECT auth.jwt() ->> 'sub')
    AND owner_id = (SELECT auth.jwt() ->> 'sub')
);

COMMIT;
```

Public object downloads do not require a user token. Uploads and deletes
require a verified Firebase session and the corresponding ownership checks.
There is no UPDATE policy: replacement images are uploaded with new UUIDs.

## Photo lifecycle

- The Android Photo Picker supports multiple images for the recipe gallery and
  individual preparation steps.
- Newly selected images remain local to the editor until the recipe is saved.
- `RecipeService` validates the draft, uploads new images using
  `SupabaseRecipePhotos`, replaces local URIs with public HTTPS URLs and validates
  the final recipe before saving through the existing recipe repository.
- Existing HTTPS image references are preserved unless explicitly removed.
  Legacy external images are not automatically migrated into Supabase.
- A failed save attempts to remove newly uploaded files. This cleanup is
  best-effort and may fail if connectivity is lost.
- `RecipePhotoCleanup` records removed Supabase photo references in the existing
  `sync_tombstones` table (`recipePhotos` marker). After recipe synchronization
  and a server read, unused owned photos are deleted. Failed deletions remain
  queued for a later synchronization. Canceling an edit does not delete files.
- The cleanup checks the owner's local and remote recipes. Future recipe
  modifications must use independent photo objects so deleting an original
  recipe does not break a copy. Cross-service operations are not atomic.

No additional Room schema migration is required for recipe photo storage.
Public photo URLs remain accessible until the corresponding objects are deleted.
Administrative photo moderation and physical removal of reported files are
separate concerns handled by the moderation module.
