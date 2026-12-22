#include <string_view>
#include <cassert>
using std::string_view;
// ASCII host normalized by the caller. A match may only start at a label boundary.
static bool matches(string_view host, string_view zone) {
    return host == zone || (host.size() > zone.size() &&
        host[host.size()-zone.size()-1] == '.' &&
        host.substr(host.size()-zone.size()) == zone);
}
static bool blocked(string_view host) {
    static constexpr string_view zones[] = {
        "doubleclick.net","googlesyndication.com","googleadservices.com",
        "google-analytics.com","adservice.google.com","adsystem.amazon.com",
        "amazon-adsystem.com","adnxs.com","adform.net","adsrvr.org",
        "scorecardresearch.com","hotjar.com","criteo.com","criteo.net",
        "pubmatic.com","rubiconproject.com","openx.net","casalemedia.com",
        "taboola.com","outbrain.com","quantserve.com","moatads.com",
        "ads.yahoo.com","bat.bing.com","smartadserver.com","demdex.net",
        "ads.twitter.com","popads.net","popcash.net","exoclick.com",
        "adroll.com","pixel.wp.com","analytics.tiktok.com","clarity.ms"
    };
    for (auto zone : zones) if (matches(host,zone)) return true;
    return false;
}
#ifdef UNIT_TEST
int main() {
    assert(blocked("ad.doubleclick.net"));
    assert(blocked("doubleclick.net"));
    assert(!blocked("notdoubleclick.net"));
    assert(!blocked("doubleclick.net.example.com"));
    assert(!blocked(""));
    assert(!blocked("google.com"));
}
#else
#include <jni.h>
extern "C" JNIEXPORT jboolean JNICALL
Java_io_antares_browser_Browser_filtered(JNIEnv* env, jclass, jstring input) {
    const char* host = env->GetStringUTFChars(input, nullptr);
    if (!host) return JNI_FALSE;
    bool deny = blocked(host);
    env->ReleaseStringUTFChars(input, host);
    return deny ? JNI_TRUE : JNI_FALSE;
}
#endif
