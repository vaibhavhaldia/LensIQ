# Privacy Policy — LensIQ

**Effective date:** 22 December 2026

**Application:** LensIQ

**Package name:** com.lensiq.app

**Developer:** VAIBHAV HALDIA

## 1. Introduction

LensIQ is an AI-powered Android application designed to help users understand their surroundings through object detection, text recognition, spatial perception, scene descriptions and intelligent photo organisation.

LensIQ follows an offline-first architecture. Its core visual recognition features operate directly on the user's device. Optional cloud-powered features require explicit user configuration and consent.

## 2. Information accessed by LensIQ

LensIQ may access or process the following information:

- Camera images and live camera frames.
- Photographs captured using the application.
- Text recognised from camera images.
- Object detection results and generated image descriptions.
- Photograph metadata, search keywords and semantic tags.
- User-configured Gemini API credentials.
- Application preferences and cloud-processing consent settings.

LensIQ does not require users to create an application account.

## 3. On-device processing

Object detection, optical character recognition and supported spatial perception features are processed locally using on-device technologies, including MediaPipe, ML Kit and ARCore.

Photographs and associated metadata are stored locally within the application's storage.

Using the core offline features does not require photographs to be uploaded to a LensIQ-operated server.

## 4. Optional cloud AI processing

LensIQ provides optional cloud-powered scene analysis and intelligent photograph tagging through the Google Gemini Developer API.

These features use a Bring Your Own Key (BYOK) model. Users must provide their own Gemini API credentials before accessing cloud AI functionality.

When users request cloud scene analysis or enable automatic cloud tagging, relevant camera images or captured photographs may be transmitted directly to Google's Gemini API for processing.

Automatic photograph tagging may occur in the background after the user has explicitly enabled this feature.

Cloud requests are transmitted using encrypted HTTPS connections.

Google processes submitted information according to its applicable privacy policies and Gemini API terms. Data retention and usage practices may vary depending on the user's Google account, API project, billing configuration and applicable service terms.

Users should avoid submitting confidential, sensitive or personally identifiable information to cloud AI services.

LensIQ does not operate an intermediary server for Gemini requests.

Relevant third-party policies:

- Google Privacy Policy: https://policies.google.com/privacy
- Gemini API Terms of Service: https://ai.google.dev/gemini-api/terms

## 5. API credential security

User-provided Gemini API credentials are stored locally using AES-256-GCM encryption, with encryption keys protected by Android Keystore.

Credentials are used to authenticate requests to the Gemini API. They are not transmitted to a LensIQ-operated server.

Users can remove their API credentials through the application's settings.

Removing or replacing credentials invalidates previous cloud-processing authorisation. However, this cannot retract information already transmitted to Google.

## 6. Application permissions

LensIQ uses Android permissions to provide its functionality:

- **Camera:** Object detection, text recognition, photography and spatial perception.
- **Internet:** Optional Gemini API requests and supported service functionality.
- **Vibration:** Haptic feedback for accessibility and application interactions.

Additional system-managed permissions may be used for background processing and device compatibility.

Camera access can be revoked through Android's application settings.

## 7. Third-party technologies

LensIQ uses third-party technologies including Google MediaPipe, ML Kit, ARCore, Gemini API and Android system services.

These technologies may process technical or diagnostic information according to their respective service policies.

LensIQ does not intentionally integrate advertising networks or developer-operated behavioural tracking services.

## 8. Data sharing

LensIQ does not sell personal information.

Images may be transmitted to Google when users explicitly request or authorise Gemini-powered functionality.

Third-party services may process information necessary to provide their functionality under their applicable policies and terms.

## 9. Data retention and deletion

Locally stored photographs, metadata and preferences remain on the device until deleted by the user or removed through Android's application data management facilities.

Users can:

- Remove their saved Gemini API credentials.
- Disable optional cloud processing.
- Clear locally stored application data through Android settings.
- Uninstall the application.

Clearing local application data does not delete information previously transmitted to third-party services. Users should refer to the relevant third-party provider for its data retention and deletion procedures.

## 10. Advertising and analytics

LensIQ does not display advertisements or intentionally use advertising identifiers for advertising purposes.

LensIQ does not operate a dedicated analytics or user-tracking backend.

## 11. Children's privacy

LensIQ is intended for adult users aged 18 years and above and is not specifically directed towards children.

## 12. AI accuracy and safety

LensIQ uses artificial intelligence to generate visual recognition results, spatial information and scene descriptions. These results may occasionally be incomplete, inaccurate or misleading.

LensIQ is an assistive information tool, not a medical device, emergency service or substitute for professional assistance, mobility aids or independent safety verification.

Users should not rely exclusively on LensIQ when navigating hazardous environments or making safety-critical decisions.

## 13. Changes to this privacy policy

This privacy policy may be updated when application functionality, data-handling practices or applicable requirements change.

The updated policy will be made available through the application's published privacy-policy page.

## 14. Contact

For privacy-related questions, concerns or requests regarding application data, please contact:

**Developer:** VAIBHAV HALDIA

**Email:** haldia.vaibhav@gmail.com

**Application:** LensIQ

**Source repository:** https://github.com/vaibhavhaldia/LensIQ
