/** The knowledge context: the documents the Aurora answers from. It depends only on the shared kernel. */
@ApplicationModule(allowedDependencies = "shared")
package br.com.aurora.knowledge;

import org.springframework.modulith.ApplicationModule;
