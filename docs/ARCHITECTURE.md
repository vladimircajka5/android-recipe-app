# RecipeApp - Application Architecture

## 1. Technology

- Language: Java
- UI: XML layouts with Material 3
- Minimum Android version: API 34
- Structure: Single Android app module

## 2. Package Organization

Base package: com.siit.recipeapp

- ui.auth - Login and registration
- ui.home - Home screen
- ui.profile - User profiles
- ui.recipe - Recipe management
- ui.cooking - Cooking mode
- ui.search - Recipe search
- ui.pantry - Ingredient inventory
- ui.shopping - Shopping lists
- ui.map - Map-related screens
- ui.admin - Administration
- data.model - Shared data models
- data.repository - Data access interfaces and implementations
- data.local - Local persistence
- data.remote - Remote data access
- domain - Optional reusable business logic

Packages are created as features are implemented.

## 3. Communication

- MainActivity contains the fragment container.
- FragmentManager handles navigation between screens.
- Shared data will be accessed through repositories.
- Features should reuse shared models instead of defining duplicate entities.
- Cross-feature dependencies should be kept minimal.

## 4. Persistence and media
- Room/SQLite is the relational offline store for personal pantry and shopping data.
- Firestore is reserved for shared online data and synchronization.
- Local changes are marked with SyncState.PENDING; remote synchronization can process those records when connectivity is available.
- Comment photos are uploaded to a private Supabase Storage bucket. Firestore stores their photo IDs.
- Device-local profile images use app-internal storage and local URIs.
- Recipe videos are represented by validated YouTube links rather than uploaded files.
- Firestore synchronization writes pending pantry and shopping changes under the signed-in user's document and merges remote records using updatedAt.
- Firebase Storage is not used. The Google Services Gradle plugin is applied only when a local google-services.json file is present.
- Deletes use Firestore tombstone documents so another device can receive the deletion during a later synchronization.