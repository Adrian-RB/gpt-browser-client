# Dependency map

No executable dependency currently declared.

| Candidate | Intended role | Status |
|---|---|---|
| GeckoView | Browser runtime/session APIs | Selected; exact release, ABI, rights and compatibility unverified |
| ChatGPT website | Remote interface/account service | External dependency; login, streaming and UI behavior unverified |
| Bundled WebExtension | Local filtering candidate | Permissions, DOM stability and feasibility unverified |
| Android SDK/Gradle/JDK | Build/runtime tooling | Versions and trust pending |
| ARB standards | Private governance reference | [Adopted pin](STANDARDS_ADOPTION.md); not executable dependency |

No private tokens, standards or account fixtures as public build dependencies. Record actual resolved dependencies and affected tests before implementation.
