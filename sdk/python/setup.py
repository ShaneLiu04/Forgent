from setuptools import setup, find_packages

setup(
    name="agentcraft-sdk",
    version="1.0.0",
    description="AgentCraft-Claw Python SDK - Agentic RAG 知识系统客户端",
    long_description=open("README.md", encoding="utf-8").read() if __import__("os").path.exists("README.md") else "",
    long_description_content_type="text/markdown",
    author="ShaneLiu04",
    author_email="919903369@qq.com",
    url="https://github.com/ShaneLiu04/AgentCraft-Claw",
    license="PolyForm-Strict-1.0.0",
    packages=find_packages(),
    python_requires=">=3.9",
    install_requires=[
        "requests>=2.28.0",
    ],
    classifiers=[
        "Development Status :: 4 - Beta",
        "Intended Audience :: Developers",
        "License :: Other/Proprietary License",
        "Programming Language :: Python :: 3",
        "Programming Language :: Python :: 3.9",
        "Programming Language :: Python :: 3.10",
        "Programming Language :: Python :: 3.11",
        "Programming Language :: Python :: 3.12",
    ],
)
