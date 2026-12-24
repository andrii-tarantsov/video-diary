/* The release archive of RNNoise 0.2 includes "os_support.h" (a header of the Opus codec) on ARM but does not
   contain it. This is the one thing used from it. */
#ifndef OS_SUPPORT_H
#define OS_SUPPORT_H

#include <string.h>

#define OPUS_CLEAR(dst, n) (memset((dst), 0, (n) * sizeof(*(dst))))

#endif
