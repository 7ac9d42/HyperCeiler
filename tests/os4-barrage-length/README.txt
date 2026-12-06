OS4 custom barrage display length: complete production callback regression

From the repository root (choose new output paths; see tests/PORTABILITY.md):
 python3 tests/os4-barrage-length/run.py --output <new-host>

Host inputs: JDK 21+, Kotlin compiler/stdlib, the Android SDK and local EzHook 1.3.0 / API102 dependencies.

run.py compiles the full current production CustomBarrageLength.kt and drives its callbacks using actual EzHook/API102. The platform Notification/Bundle/Spannable and vendor business bodies are explicit host fixtures. It does not run vendor DEX, ART or a phone. 139 positives include all six style-selector values, both notification orientations, boundary/emoji/newline cases, actual captured WeChat return, two cache fields, icon/extra spans, original business gates/exceptions/skips, independent threads, nesting, repeat/foreign objects and five-stage rollback. Only feature-local hooks may be installed; the old global String hooks are no longer supported.

Selection is captured at Barrage process startup. Existing 36 means system default (actual notification 31/11), not an enforced 36. Valid non-default 12..108 count normalized String UTF-16 units before ellipsis, without icon prefix; valid surrogate pairs are not split. Original input filters, scheduling and all style business branches run unchanged. ZWJ/grapheme and actual geometry remain device acceptance work.
