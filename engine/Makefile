CXXFLAGS ?= -std=c++17 -O2 -Wall -Wextra -Iinclude
test: tests/test_dsp.cpp $(wildcard include/mixdj/*.h)
	$(CXX) $(CXXFLAGS) $< -o build_test && ./build_test
clean:
	rm -f build_test
